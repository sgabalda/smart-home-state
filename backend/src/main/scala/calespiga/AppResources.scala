package calespiga

import calespiga.config.ConfigLoader
import calespiga.executor.DirectExecutor
import calespiga.executor.Executor
import calespiga.executor.ScheduledExecutor
import calespiga.http.Endpoints
import calespiga.http.FormSubmission
import calespiga.http.FormSubmissionsEventAdapter
import calespiga.model.Event
import calespiga.model.Event.FeedbackEventData
import calespiga.model.StateRevision
import calespiga.mqtt.ActionToMqttProducer
import calespiga.mqtt.InputTopicsManager
import calespiga.mqtt.MqttToEventInputProcessor
import calespiga.mqtt.victron.GridSetpointController
import calespiga.mqtt.victron.VictronManager
import calespiga.mqtt.victron.VictronMessagesConverter
import calespiga.persistence.StatePersistence
import calespiga.processor.StateProcessor
import calespiga.processor.grid.GridTariffSource
import calespiga.ui.UserInterfaceManager
import cats.effect.IO
import cats.effect.Ref
import cats.effect.Resource
import cats.effect.ResourceIO
import cats.effect.std.Queue
import fs2.Stream
import fs2.concurrent.SignallingRef
import java.time.ZoneId
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

final case class AppResources(
    errorManager: ErrorManager,
    statePersistence: StatePersistence,
    inputStream: Stream[IO, Event],
    processor: StateProcessor,
    executor: Executor,
    consolidatedState: SignallingRef[IO, Option[StateRevision]]
)

object AppResources {
  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  def resource(
      externalInterfaces: ExternalInterfaces
  ): ResourceIO[AppResources] =
    for {
      _ <- Resource.eval(
        logger.info("Starting application resource initialization")
      )
      appConfig <- ConfigLoader.loadResource
      inputTopicsManager = InputTopicsManager.apply
      healthStatusManager <- HealthStatusManager()
      mqttProducer <- externalInterfaces.mqttProducer(
        appConfig.mqttConfig,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.MqttProducer
        )
      )
      mqttConsumer <- externalInterfaces.mqttConsumer(
        appConfig.mqttConfig,
        inputTopicsManager.inputTopics,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.MqttConsumer
        )
      )
      victronMessagesConverter =
        VictronMessagesConverter(appConfig.victronMqttConfig)
      victronMqttClient <- externalInterfaces.victronMqttClient(
        appConfig.victronMqttConfig,
        victronMessagesConverter.topics,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.VictronMqttConsumer
        )
      )
      victronManager =
        VictronManager(
          victronMqttClient,
          victronMqttClient,
          victronMessagesConverter,
          appConfig.victronMqttConfig
        )
      gridSetpointController <- GridSetpointController(
        victronManager,
        appConfig.victronMqttConfig.gridSetpointRampStepWatts,
        appConfig.victronMqttConfig.gridSetpointRampStepInterval
      )
      mqttInputProcessor = MqttToEventInputProcessor(
        mqttConsumer,
        inputTopicsManager.inputTopicsConversions
      )
      uiBlacklist <- Ref.of[IO, Set[String]](Set.empty).toResource
      mqttActionToProducer = ActionToMqttProducer(mqttProducer)
      openHabApiClient <- externalInterfaces.apiClient(
        appConfig.uiConfig.openHabConfig,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.OpenHabRestClient
        ),
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.OpenHabWebsocketClient
        )
      )
      userInterfaceManager <- UserInterfaceManager(
        openHabApiClient,
        appConfig.uiConfig,
        uiBlacklist = uiBlacklist
      ).toResource
      feedbackQueue <- Queue.unbounded[IO, FeedbackEventData].toResource
      directExecutor = DirectExecutor(
        userInterfaceManager,
        mqttActionToProducer,
        feedbackQueue,
        gridSetpointController
      )
      errorManager <- ErrorManager()
      scheduledExecutor <- ScheduledExecutor(directExecutor, errorManager)
      executor = Executor(directExecutor, scheduledExecutor)
      stateRevRef <- SignallingRef[IO]
        .of[Option[StateRevision]](None)
        .toResource
      statePersistence <- externalInterfaces.statePersistence(
        appConfig.statePersistenceConfig,
        errorManager,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.StatePersistence
        )
      )
      zoneId = ZoneId.of(appConfig.system.timezone)
      processor = StateProcessor(
        appConfig.processor,
        zoneId
      )
      formSubmissionsQueue <- Queue.unbounded[IO, FormSubmission].toResource
      _ <- Endpoints(
        stateRevRef,
        formSubmissionsQueue,
        healthStatusManager,
        appConfig.httpServerConfig
      )
      tariffSource = GridTariffSource(zoneId)
      inputStream = buildInputStream(
        mqttInputProcessor,
        userInterfaceManager,
        tariffSource,
        victronManager,
        feedbackQueue,
        formSubmissionsQueue,
        errorManager
      )
      _ <- Resource.eval(
        logger.info("Application resources initialized successfully")
      )
    } yield AppResources(
      errorManager,
      statePersistence,
      inputStream,
      processor,
      executor,
      stateRevRef
    )

  private def buildInputStream(
      mqttInputProcessor: MqttToEventInputProcessor,
      userInterfaceManager: UserInterfaceManager,
      gridTariffSource: GridTariffSource,
      victronManager: VictronManager,
      feedbackQueue: Queue[IO, FeedbackEventData],
      formEventQueue: Queue[IO, FormSubmission],
      errorManager: ErrorManager
  ): Stream[IO, Event] = {

    (Stream.emit(Right(Event.System.StartupEvent)) ++
      mqttInputProcessor.inputEventsStream
        .merge(
          userInterfaceManager.userInputEventsStream
        )
        .merge(
          gridTariffSource.events.map(Right(_))
        )
        .merge(
          Stream
            .fromQueueUnterminated(feedbackQueue)
            .map(Right(_))
        )
        .merge(victronManager.inputEventsStream))
      .evalMapFilter {
        case Left(value) =>
          errorManager.manageError(value).as(None)
        case Right(value) =>
          IO.realTimeInstant.map(instant => Some(Event(instant, value)))
      }
      .merge(
        Stream
          .fromQueueUnterminated(formEventQueue)
          .evalMap(subm =>
            IO.realTimeInstant.map(FormSubmissionsEventAdapter(subm, _))
          )
      )

  }

}
