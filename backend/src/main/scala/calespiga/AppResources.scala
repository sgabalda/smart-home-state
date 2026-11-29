package calespiga

import calespiga.config.ConfigLoader
import calespiga.executor.DirectExecutor
import calespiga.executor.Executor
import calespiga.executor.ScheduledExecutor
import calespiga.http.Endpoints
import calespiga.model.Event
import calespiga.model.Event.EventData
import calespiga.model.Event.FeedbackEventData
import calespiga.model.Event.Power.HomeConsumptionPowerReported
import calespiga.model.State
import calespiga.mqtt.ActionToMqttProducer
import calespiga.mqtt.InputTopicsManager
import calespiga.mqtt.MqttToEventInputProcessor
import calespiga.mqtt.victron.VictronManager
import calespiga.mqtt.victron.VictronMessagesConverter
import calespiga.persistence.StatePersistence
import calespiga.power.PowerDataSource
import calespiga.processor.StateProcessor
import calespiga.processor.grid.GridTariffSource
import calespiga.ui.UserInterfaceManager
import cats.effect.IO
import cats.effect.Ref
import cats.effect.Resource
import cats.effect.ResourceIO
import cats.effect.std.Queue
import fs2.Stream
import java.time.ZoneId
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

final case class AppResources(
    errorManager: ErrorManager,
    statePersistence: StatePersistence,
    inputStream: Stream[IO, Event],
    processor: StateProcessor,
    executor: Executor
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
      victronMqttConsumer <- externalInterfaces.victronMqttConsumer(
        appConfig.victronMqttConfig,
        victronMessagesConverter.topics,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.VictronMqttConsumer
        )
      )
      victronManager =
        VictronManager(victronMqttConsumer, victronMessagesConverter)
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
        feedbackQueue
      )
      errorManager <- ErrorManager()
      scheduledExecutor <- ScheduledExecutor(directExecutor, errorManager)
      executor = Executor(directExecutor, scheduledExecutor)
      stateRef <- Ref.of[IO, Option[State]](None).toResource
      statePersistence <- externalInterfaces.statePersistence(
        appConfig.statePersistenceConfig,
        errorManager,
        stateRef,
        healthStatusManager.componentHealthManager(
          HealthStatusManager.Component.StatePersistence
        )
      )
      zoneId = ZoneId.of(appConfig.system.timezone)
      processor = StateProcessor(
        appConfig.processor,
        zoneId
      )
      _ <- Endpoints(stateRef, healthStatusManager, appConfig.httpServerConfig)
      sunnyBoy <- externalInterfaces.sunnyBoyApiClient(
        appConfig.powerProduction.sunnyBoy
      )
      powerSource = PowerDataSource(sunnyBoy)
      tariffSource = GridTariffSource(zoneId)
      inputStream = buildInputStream(
        mqttInputProcessor,
        userInterfaceManager,
        powerSource,
        tariffSource,
        victronManager,
        feedbackQueue,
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
      executor
    )

  private def buildInputStream(
      mqttInputProcessor: MqttToEventInputProcessor,
      userInterfaceManager: UserInterfaceManager,
      powerDataSource: PowerDataSource,
      gridTariffSource: GridTariffSource,
      victronManager: VictronManager,
      feedbackQueue: Queue[IO, FeedbackEventData],
      errorManager: ErrorManager
  ): Stream[IO, Event] = {
    val mqttEvents: Stream[IO, Either[ErrorManager.Error, EventData]] =
      mqttInputProcessor.inputEventsStream.flatMap {
        case Left(error) =>
          Stream.emit(Left(error))
        case Right(homeConsumption: HomeConsumptionPowerReported) =>
          Stream.emit(Right(homeConsumption)) ++
            Stream
              .eval(powerDataSource.getEnergyProductionInfo(homeConsumption))
              .map(_.map(powerStatus => powerStatus: EventData))
        case Right(event) =>
          Stream.emit(Right(event))
      }

    (Stream.emit(Right(Event.System.StartupEvent)) ++
      mqttEvents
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
          value match
            case ErrorManager.ErrorWithEvent(value, error) =>
              errorManager.manageError(error) *>
                IO.realTimeInstant.map(instant => Some(Event(instant, value)))
            case otherError =>
              errorManager.manageError(otherError).as(None)
        case Right(value) =>
          IO.realTimeInstant.map(instant => Some(Event(instant, value)))
      }

  }

}
