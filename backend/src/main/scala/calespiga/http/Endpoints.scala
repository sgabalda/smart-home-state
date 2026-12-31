package calespiga.http

import calespiga.HealthStatusManager
import calespiga.config.HttpServerConfig
import calespiga.model.Event
import calespiga.model.FanSignal
import calespiga.model.HeaterSignal
import calespiga.model.OfflineOnlineSignal
import calespiga.model.State
import calespiga.model.StateRevision
import calespiga.shared.ApiContracts
import calespiga.shared.ApiRevision
import calespiga.shared.BatteriesClosetSettings
import calespiga.shared.RangeDouble
import calespiga.shared.ServerMessage
import calespiga.shared.SystemStatus
import cats.effect._
import cats.effect.std.Queue
import cats.syntax.all.*
import fs2.Stream
import fs2.concurrent.SignallingRef
import io.circe.generic.auto._
import io.circe.syntax.*
import org.http4s._
import org.http4s.dsl.io._
import org.http4s.netty.server.NettyServerBuilder
import org.http4s.server.websocket.WebSocketBuilder2
import org.http4s.websocket.WebSocketFrame
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import scala.concurrent.duration.FiniteDuration
import sttp.capabilities.fs2.Fs2Streams
import sttp.model.StatusCode
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._
import sttp.tapir.server.http4s.Http4sServerInterpreter

object Endpoints {

  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  val stateEndpoint: PublicEndpoint[Unit, String, State, Fs2Streams[IO]] =
    endpoint.get
      .in("state")
      .errorOut(stringBody)
      .out(jsonBody[State])

  val healthEndpoint: PublicEndpoint[Unit, String, String, Fs2Streams[IO]] =
    endpoint.get
      .in("health")
      .errorOut(statusCode(StatusCode.InternalServerError).and(stringBody))
      .out(stringBody)

  private def routes(
      ref: SignallingRef[IO, Option[StateRevision]],
      formSubmissionsQueue: Queue[IO, FormSubmission],
      healthStatusManager: HealthStatusManager,
      httpConfig: HttpServerConfig,
      webSocketBuilder: WebSocketBuilder2[IO]
  ): HttpRoutes[IO] = {

    val stateEndpointLogic = stateEndpoint.serverLogic { _ =>
      ref.get.map {
        case Some(stateRev) => Right(stateRev.state)
        case None           => Left("State not initialized")
      }
    }

    val healthEndpointLogic = healthEndpoint.serverLogic { _ =>
      healthStatusManager.status.map {
        case HealthStatusManager.Healthy =>
          Right("Healthy")
        case HealthStatusManager.Unhealthy(reason) =>
          Left(reason)
      }
    }

    val systemStatusEndpointLogic =
      ApiContracts.systemStatusEndpoint.serverLogicSuccess[IO] { _ =>
        ref.get.map(_.map(_.state).fold(defaultSystemStatus)(systemStatus))
      }

    val responseNotInitialized = Left(("State not initialized"))
    val batClosetSettings = (state: State, revision: StateRevision.Revision) =>
      Right(
        BatteriesClosetSettings(
          ApiRevision(revision.startupId, revision.batteriesClosetRevision),
          state.temperatures.goalBatteriesClosetTemperature,
          FanModeAdapter.fanMode(state.fans.fanBatteriesLatestCommandReceived)
        )
      )
    val batteriesClosetRange = RangeDouble(
      httpConfig.uiFormsConfig.batteriesClosetSettingsConfig.goalTemperatureMinimum,
      httpConfig.uiFormsConfig.batteriesClosetSettingsConfig.goalTemperatureMaximum
    ).fold(
      e => throw e,
      r => r
    ) // deliverately fail at startup if the range is not well configured

    val batteriesClosetSettingsEndpointLogic =
      ApiContracts.batteriesClosetSettingsEndpoint.serverLogic { _ =>
        ref.get.map {
          case None =>
            responseNotInitialized
          case Some(StateRevision(state, revision)) =>
            batClosetSettings(state, revision)
        }

      }

    val updateBatteriesClosetSettingsEndpointLogic =
      ApiContracts.updateBatteriesClosetSettingsEndpoint.serverLogic {
        request =>
          ref.get.flatMap {
            case None =>
              IO.pure(responseNotInitialized)
            case Some(StateRevision(state, revision)) =>
              val goalTemperature = request.goalBatteriesClosetTemperature
              val isGoalTemperatureOutOfRange =
                !batteriesClosetRange.isWithinInclusive(goalTemperature)

              if (isGoalTemperatureOutOfRange) {
                IO.pure(
                  Left(
                    (batteriesClosetRange)
                  )
                )
              } else if (
                request.revision.startedAt != revision.startupId ||
                request.revision.sequence != revision.batteriesClosetRevision
              ) {
                // Initial check already failed, no need to put the submission in the queue
                IO.pure(batClosetSettings(state, revision).swap)
              } else {
                // Initial check succeeded, put the submission in the queue and wait for validation via the deferred

                for {
                  deferred <- Deferred[IO, Boolean]
                  event = Event.Temperature.BatteriesClosetSettingsChanged(
                    request.goalBatteriesClosetTemperature,
                    FanModeAdapter.fanModeToCommand(request.fanMode)
                  )
                  submission = FormSubmission(
                    event,
                    request.revision.startedAt,
                    request.revision.sequence,
                    deferred
                  )
                  _ <- formSubmissionsQueue.offer(submission)
                  success <- deferred.get
                  result <-
                    if (success) {
                      IO.pure(Right(()))
                    } else {
                      ref.get.map {
                        case None =>
                          responseNotInitialized
                        case Some(StateRevision(state, revision)) =>
                          batClosetSettings(state, revision).swap
                      }
                    }
                } yield result

              }

          }
      }

    val httpRoutes = Http4sServerInterpreter[IO]().toRoutes(
      List(
        stateEndpointLogic,
        healthEndpointLogic,
        systemStatusEndpointLogic,
        batteriesClosetSettingsEndpointLogic,
        updateBatteriesClosetSettingsEndpointLogic
      )
    )

    val webSocketRoutes = HttpRoutes.of[IO] { case GET -> Root / "ws" =>
      val send =
        serverMessages(ref, httpConfig.websocketDebouncePeriod).map(message =>
          WebSocketFrame.Text(message.asJson.noSpaces)
        )
      val receive: fs2.Pipe[IO, WebSocketFrame, Unit] = _.evalMap {
        case _: WebSocketFrame.Text =>
          IO.raiseError[Unit](
            new UnsupportedOperationException(
              "Client WebSocket messages are not supported yet"
            )
          )
        case _: WebSocketFrame.Binary =>
          IO.raiseError[Unit](
            new UnsupportedOperationException(
              "Binary WebSocket messages are not supported"
            )
          )
        case _ => IO.unit
      }
      webSocketBuilder.build(send, receive) <* logger.info(
        "New websocket connection opened"
      )
    }

    webSocketRoutes <+> httpRoutes
  }

  private[http] def webSocketApp(
      ref: SignallingRef[IO, Option[StateRevision]],
      formEvents: Queue[IO, FormSubmission],
      healthStatusManager: HealthStatusManager,
      httpConfig: HttpServerConfig
  ): WebSocketBuilder2[IO] => HttpApp[IO] =
    webSocketBuilder =>
      routes(
        ref,
        formEvents,
        healthStatusManager,
        httpConfig,
        webSocketBuilder
      ).orNotFound

  private[http] def serverMessages(
      ref: SignallingRef[IO, Option[StateRevision]],
      debouncePeriod: FiniteDuration
  ): Stream[IO, ServerMessage] = {
    val statuses = ref.discrete
      .collect { case Some(stateRev) => stateRev.state }
      .map(systemStatus(_))
      .filterWithPrevious(_ != _) // only emit if changed

    statuses.pull.uncons1.flatMap {
      case Some((snapshot, updates)) =>
        fs2.Pull.output1[IO, ServerMessage](ServerMessage.Snapshot(snapshot)) >>
          updates
            .debounce(debouncePeriod)
            .map(status => ServerMessage.Update(status))
            .pull
            .echo
      case None => fs2.Pull.done
    }.stream
  }

  private val defaultSystemStatus =
    SystemStatus(
      SystemStatus.Energy(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
      SystemStatus.Temperatures(0.0)
    )

  private def systemStatus(state: State): SystemStatus =
    SystemStatus(
      SystemStatus.Energy(
        state.powerManagement.production.powerProduced.fold(0.0)(_.toDouble),
        state.powerManagement.production.powerDiscarded.fold(0.0)(_.toDouble),
        state.powerManagement.powerFromNetwork.fold(0.0)(_.toDouble),
        state.powerManagement.homeConsumption.fold(0.0)(_.toDouble),
        state.battery.power.fold(0.0)(_.toDouble),
        state.battery.soc.fold(0.0)(_.toDouble)
      ),
      SystemStatus.Temperatures(
        state.battery.temperature.fold(0.0)(_.toDouble),
        state.temperatures.externalTemperature.getOrElse(0.0),
        state.temperatures.batteriesClosetTemperature.getOrElse(0.0),
        state.temperatures.electronicsTemperature.getOrElse(0.0),
        state.heater.temperature.getOrElse(0.0),
        state.fans.fanBatteriesStatus == FanSignal.On,
        state.fans.fanBatteriesLatestCommandSent
          .contains(state.fans.fanBatteriesStatus),
        state.fans.fanElectronicsStatus == FanSignal.On,
        state.fans.fanElectronicsLatestCommandSent
          .contains(state.fans.fanElectronicsStatus),
        state.temperatures.online.contains(OfflineOnlineSignal.Offline),
        state.heater.isHot == HeaterSignal.Hot,
        state.heater.online.contains(OfflineOnlineSignal.Offline)
      )
    )

  def apply(
      ref: SignallingRef[IO, Option[StateRevision]],
      formEventsQueue: Queue[IO, FormSubmission],
      healthStatusManager: HealthStatusManager,
      httpServerConfig: HttpServerConfig
  ): Resource[IO, Unit] =
    NettyServerBuilder[IO]
      .withHttpWebSocketApp(
        webSocketApp(
          ref,
          formEventsQueue,
          healthStatusManager,
          httpServerConfig
        )
      )
      .bindHttp(httpServerConfig.port, httpServerConfig.host)
      .resource
      .as(())
}
