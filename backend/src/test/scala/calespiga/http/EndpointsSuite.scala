package calespiga.http

import calespiga.HealthStatusManager
import calespiga.config.BatteriesClosetSettingsConfig
import calespiga.config.HttpServerConfig
import calespiga.config.UIFormsConfig
import calespiga.http.FormSubmission
import calespiga.model.Event
import calespiga.model.FanSignal
import calespiga.model.HeaterSignal
import calespiga.model.OfflineOnlineSignal
import calespiga.model.State
import calespiga.model.StateRevision
import calespiga.shared.ApiRevision
import calespiga.shared.BatteriesClosetSettings
import calespiga.shared.FanMode
import calespiga.shared.ServerMessage
import calespiga.shared.SystemStatus
import cats.effect.IO
import cats.effect.std.Queue
import cats.effect.testkit.TestControl
import com.softwaremill.quicklens._
import fs2.concurrent.SignallingRef
import io.circe.generic.auto.*
import io.circe.syntax.*
import munit.CatsEffectSuite
import org.http4s.netty.server.NettyServerBuilder
import scala.concurrent.duration.*

final class EndpointsSuite extends CatsEffectSuite {

  private def httpRequest(
      port: Int,
      method: String,
      body: Option[String] = None
  ): IO[(Int, String)] =
    IO.blocking {
      val connection = java.net.URI
        .create(
          s"http://127.0.0.1:$port/api/forms/batteries-closet"
        )
        .toURL
        .openConnection()
        .asInstanceOf[java.net.HttpURLConnection]
      connection.setRequestMethod(method)
      connection.setRequestProperty("Connection", "close")
      body.foreach { requestBody =>
        connection.setDoOutput(true)
        connection.setRequestProperty("Content-Type", "application/json")
        val output = connection.getOutputStream
        output.write(
          requestBody.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        )
        output.close()
      }
      val status = connection.getResponseCode
      val stream =
        if (status < 400) connection.getInputStream
        else connection.getErrorStream
      val responseBody =
        if (stream == null) ""
        else {
          val source = scala.io.Source.fromInputStream(stream)
          try source.mkString
          finally source.close()
        }
      connection.disconnect()
      (status, responseBody)
    }

  val httpConfig = HttpServerConfig(
    "127.0.0.1",
    666,
    0.seconds,
    UIFormsConfig(
      BatteriesClosetSettingsConfig(
        10,
        30
      )
    )
  )

  val initialRevision = StateRevision.Revision("mockStartupId")
  val initialState = StateRevision(State(), initialRevision)

  test(
    "WebSocket emits a snapshot first and full updates when shared state changes"
  ) {
    val updatedState = initialState
      .modify(_.state)
      .setTo(
        State(
          powerManagement = State.PowerManagement(
            production = State.PowerProduction(
              powerProduced = Some(2100.0f),
              powerDiscarded = Some(275.0f)
            ),
            powerFromNetwork = Some(-350.0f),
            homeConsumption = Some(1560.0f)
          ),
          battery = State.Battery(
            power = Some(-180.0f),
            soc = Some(68.0f),
            temperature = Some(27.5f)
          ),
          temperatures = State.Temperatures(
            externalTemperature = Some(12.5),
            batteriesClosetTemperature = Some(28.5),
            electronicsTemperature = Some(31.5),
            online = Some(OfflineOnlineSignal.Offline)
          ),
          fans = State.Fans(
            fanBatteriesLatestCommandSent = Some(FanSignal.On),
            fanBatteriesStatus = FanSignal.On,
            fanElectronicsLatestCommandSent = Some(FanSignal.On),
            fanElectronicsStatus = FanSignal.Off
          ),
          heater = State.Heater(
            isHot = HeaterSignal.Hot,
            temperature = Some(52.4),
            online = Some(OfflineOnlineSignal.Offline)
          )
        )
      )

    SignallingRef[IO].of[Option[StateRevision]](Some(initialState)).flatMap {
      ref =>
        Endpoints
          .serverMessages(ref, 0.seconds)
          .evalMapAccumulate(0) {
            case (0, message) =>
              ref.set(Some(updatedState)).as((1, message))
            case (index, message) =>
              IO.pure((index + 1, message))
          }
          .take(2)
          .compile
          .toList
          .map { indexedMessages =>
            assertEquals(
              indexedMessages.map(_._2),
              List(
                ServerMessage.Snapshot(
                  SystemStatus(
                    SystemStatus.Energy(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    SystemStatus.Temperatures(0.0)
                  )
                ),
                ServerMessage.Update(
                  SystemStatus(
                    SystemStatus.Energy(2100.0, 275.0, -350.0, 1560.0, -180.0,
                      68.0),
                    SystemStatus.Temperatures(
                      27.5,
                      12.5,
                      28.5,
                      31.5,
                      52.4,
                      batteryFanOn = true,
                      batteryFanSynchronized = true,
                      electronicsFanOn = false,
                      electronicsFanSynchronized = false,
                      temperatureControllerOffline = true,
                      heaterHot = true,
                      heaterControllerOffline = true
                    )
                  )
                )
              )
            )
          }
    }
  }

  test("does not emit states that transform to the same SystemStatus") {

    val sameStatusState = initialState
      .modify(_.state)
      .setTo(
        State(
          powerManagement = State.PowerManagement(
            production = State.PowerProduction(powerAvailable = Some(1200.0f))
          )
        )
      )
    val updatedState = initialState
      .modify(_.state)
      .setTo(
        State(
          powerManagement = State.PowerManagement(
            production = State.PowerProduction(powerProduced = Some(2100.0f))
          )
        )
      )

    val program =
      SignallingRef[IO].of[Option[StateRevision]](Some(initialState)).flatMap {
        ref =>
          Queue.unbounded[IO, ServerMessage].flatMap { queue =>
            Endpoints
              .serverMessages(ref, 40.millis)
              .evalMap(queue.offer)
              .compile
              .drain
              .start
              .bracket { _ =>
                for {
                  snapshot <- queue.take
                  _ <- ref.set(Some(sameStatusState))
                  _ <- IO.sleep(70.millis)
                  unchanged <- queue.tryTake
                  _ <- ref.set(Some(updatedState))
                  update <- queue.take.timeout(500.millis)
                } yield {
                  assertEquals(
                    snapshot,
                    ServerMessage.Snapshot(
                      SystemStatus(
                        SystemStatus.Energy(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                        SystemStatus.Temperatures(0.0)
                      )
                    )
                  )
                  assertEquals(unchanged, None)
                  assertEquals(
                    update,
                    ServerMessage.Update(
                      SystemStatus(
                        SystemStatus.Energy(2100.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                        SystemStatus.Temperatures(0.0)
                      )
                    )
                  )
                }
              }(_.cancel)
          }
      }

    TestControl.executeEmbed(program)
  }

  test(
    "debounces changed statuses and emits only the latest status in the window"
  ) {
    val firstUpdate = StateRevision(
      State(
        powerManagement = State.PowerManagement(
          production = State.PowerProduction(powerProduced = Some(1000.0f))
        )
      ),
      initialRevision
    )
    val latestUpdate = StateRevision(
      State(
        powerManagement = State.PowerManagement(
          production = State.PowerProduction(powerProduced = Some(2200.0f))
        )
      ),
      initialRevision
    )

    val program =
      SignallingRef[IO].of[Option[StateRevision]](Some(initialState)).flatMap {
        ref =>
          Queue.unbounded[IO, ServerMessage].flatMap { queue =>
            Endpoints
              .serverMessages(ref, 80.millis)
              .evalMap(queue.offer)
              .compile
              .drain
              .start
              .bracket { _ =>
                for {
                  snapshot <- queue.take
                  _ <- ref.set(Some(firstUpdate))
                  _ <- IO.sleep(15.millis)
                  _ <- ref.set(Some(latestUpdate))
                  _ <- IO.sleep(30.millis)
                  beforeDebounce <- queue.tryTake
                  update <- queue.take.timeout(500.millis)
                  _ <- IO.sleep(100.millis)
                  extraUpdate <- queue.tryTake
                } yield {
                  assertEquals(
                    snapshot,
                    ServerMessage.Snapshot(
                      SystemStatus(
                        SystemStatus.Energy(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                        SystemStatus.Temperatures(0.0)
                      )
                    )
                  )
                  assertEquals(beforeDebounce, None)
                  assertEquals(
                    update,
                    ServerMessage.Update(
                      SystemStatus(
                        SystemStatus.Energy(2200.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                        SystemStatus.Temperatures(0.0)
                      )
                    )
                  )
                  assertEquals(extraUpdate, None)
                }
              }(_.cancel)
          }
      }

    TestControl.executeEmbed(program)
  }

  test("accepts WebSocket upgrade requests through the Netty server") {
    val program = for {
      defaultStateRev <- StateRevision.default
      ref <- SignallingRef[IO].of[Option[StateRevision]](Some(defaultStateRev))
      formEvents <- Queue.unbounded[IO, FormSubmission]
      status <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints
              .webSocketApp(
                ref,
                formEvents,
                healthStatusManager,
                httpConfig
              )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            IO.blocking {
              val socket = new java.net.Socket()
              try {
                socket.setSoTimeout(2000)
                socket.connect(
                  new java.net.InetSocketAddress(
                    "127.0.0.1",
                    server.address.getPort
                  ),
                  2000
                )

                val request = Seq(
                  "GET /ws HTTP/1.1",
                  s"Host: 127.0.0.1:${server.address.getPort}",
                  "Connection: Upgrade",
                  "Upgrade: websocket",
                  "Sec-WebSocket-Version: 13",
                  "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ=="
                ).mkString("\r\n") + "\r\n\r\n"
                socket.getOutputStream.write(
                  request.getBytes(java.nio.charset.StandardCharsets.US_ASCII)
                )
                socket.getOutputStream.flush()

                val reader = new java.io.BufferedReader(
                  new java.io.InputStreamReader(
                    socket.getInputStream,
                    java.nio.charset.StandardCharsets.US_ASCII
                  )
                )
                reader.readLine()
              } finally {
                socket.close()
              }
            }
          }
      }
    } yield status

    program.map(statusLine =>
      assertEquals(statusLine, "HTTP/1.1 101 Switching Protocols")
    )
  }

  test(
    "serves batteries closet settings when GET received, with the right revision"
  ) {
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](
        Some(initialState)
      )
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              getResponse <- httpRequest(server.address.getPort, "GET")
            } yield (getResponse)
          }
      }
    } yield result

    program.map { case (getResponse) =>
      assertEquals(getResponse._1, 200)
      assert(getResponse._2.contains("\"fanMode\":\"automatic\""))
      assert(getResponse._2.contains("\"goalBatteriesClosetTemperature\":20.0"))
      assert(getResponse._2.contains("\"startedAt\":\"mockStartupId\""))
      assert(getResponse._2.contains("\"sequence\":0"))
    }
  }

  test("returns 503 when GET received but no state yet") {
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](None)
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              getResponse <- httpRequest(server.address.getPort, "GET")
            } yield (getResponse)
          }
      }
    } yield result

    program.map { case (getResponse) =>
      assertEquals(getResponse._1, 503)
    }
  }

  test("returns 204 on correct PUT after deferred validation") {
    val initial = BatteriesClosetSettings(
      ApiRevision(
        initialState.revision.startupId,
        initialState.revision.batteriesClosetRevision
      ),
      20.0,
      FanMode.Automatic
    )
    val updated = initial
      .modify(_.goalBatteriesClosetTemperature)
      .setTo(24d)
      .modify(_.fanMode)
      .setTo(FanMode.On)
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](
        Some(initialState)
      )
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              putResponseFiber <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(updated.asJson.noSpaces)
              ).start
              queuedPutEvent <- formEvents.take
              _ <- queuedPutEvent.success.complete(true)
              putResponse <- putResponseFiber.joinWithNever
            } yield (putResponse, queuedPutEvent)
          }
      }
    } yield result

    program.map { case (putResponse, queuedEvent) =>
      assertEquals(putResponse._1, 204)
      assertEquals(
        queuedEvent.data,
        (
          Event.Temperature.BatteriesClosetSettingsChanged(
            24.0,
            FanSignal.TurnOn
          )
        )
      )
      assertEquals(
        queuedEvent.revisionToCheck,
        (initial.revision.sequence)
      )
      assertEquals(
        queuedEvent.startupId,
        (initial.revision.startedAt)
      )
    }
  }

  test(
    "returns 422 with the configured interval for out-of-range goal temperatures"
  ) {
    val initial = BatteriesClosetSettings(
      ApiRevision(
        initialState.revision.startupId,
        initialState.revision.batteriesClosetRevision
      ),
      9.9,
      FanMode.Automatic
    )
    val tooHigh = BatteriesClosetSettings(
      initial.revision,
      30.1,
      FanMode.Automatic
    )
    val minimum = BatteriesClosetSettings(
      initial.revision,
      10.0,
      FanMode.Off
    )
    val maximum = BatteriesClosetSettings(
      initial.revision,
      30.0,
      FanMode.Off
    )
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](
        Some(initialState)
      )
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              lowResponse <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(initial.asJson.noSpaces)
              )
              highResponse <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(tooHigh.asJson.noSpaces)
              )
              minimumResponseFiber <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(minimum.asJson.noSpaces)
              ).start
              minimumEvent <- formEvents.take
              _ <- minimumEvent.success.complete(true)
              minimumResponse <- minimumResponseFiber.joinWithNever
              maximumResponseFiber <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(maximum.asJson.noSpaces)
              ).start
              maximumEvent <- formEvents.take
              _ <- maximumEvent.success.complete(true)
              maximumResponse <- maximumResponseFiber.joinWithNever
              queuedEvent <- formEvents.tryTake
            } yield (
              lowResponse,
              highResponse,
              minimumResponse,
              minimumEvent,
              maximumResponse,
              maximumEvent,
              queuedEvent
            )
          }
      }
    } yield result

    program.map {
      case (
            lowResponse,
            highResponse,
            minimumResponse,
            minimumEvent,
            maximumResponse,
            maximumEvent,
            queuedEvent
          ) =>
        assertEquals(lowResponse, (422, "{\"start\":10.0,\"end\":30.0}"))
        assertEquals(highResponse, (422, "{\"start\":10.0,\"end\":30.0}"))
        assertEquals(minimumResponse._1, 204)
        assertEquals(
          minimumEvent.data,
          Event.Temperature.BatteriesClosetSettingsChanged(
            10.0,
            FanSignal.TurnOff
          )
        )
        assertEquals(maximumResponse._1, 204)
        assertEquals(
          maximumEvent.data,
          Event.Temperature.BatteriesClosetSettingsChanged(
            30.0,
            FanSignal.TurnOff
          )
        )
        assertEquals(queuedEvent, None)
    }
  }

  test("returns 409 on PUT directly if sequences not match with ref revision") {
    val initial = BatteriesClosetSettings(
      ApiRevision(
        initialState.revision.startupId,
        initialState.revision.batteriesClosetRevision
      ),
      20.0,
      FanMode.Automatic
    )
    val stale = initial
      .modify(_.goalBatteriesClosetTemperature)
      .setTo(25d)
      .modify(_.fanMode)
      .setTo(FanMode.Off)
      .modify(_.revision.sequence)(_ - 1)
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](
        Some(initialState)
      )
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              staleResponse <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(stale.asJson.noSpaces)
              )
            } yield (staleResponse)
          }
      }
    } yield result

    program.map { case (staleResponse) =>
      assert(staleResponse._2.contains("\"fanMode\":\"automatic\""))
      assert(
        staleResponse._2.contains("\"goalBatteriesClosetTemperature\":20.0")
      )
      assertEquals(staleResponse._1, 409)
    }
  }

  test("returns 409 on PUT after no success on processing the event") {
    val initial = BatteriesClosetSettings(
      ApiRevision(
        initialState.revision.startupId,
        initialState.revision.batteriesClosetRevision
      ),
      20.0,
      FanMode.Automatic
    )
    val updated = initial
      .modify(_.goalBatteriesClosetTemperature)
      .setTo(24d)
      .modify(_.fanMode)
      .setTo(FanMode.On)

    val modifiedState = initialState
      .modify(_.revision.batteriesClosetRevision)
      .setTo(22L)
      .modify(_.state.temperatures.goalBatteriesClosetTemperature)
      .setTo(30d)
      .modify(_.state.fans.fanBatteriesLatestCommandReceived)
      .setTo(FanSignal.TurnOff)

    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](
        Some(initialState)
      )
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              putResponseFiber <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(updated.asJson.noSpaces)
              ).start
              queuedPutEvent <- formEvents.take
              // state ref changes to another revision
              _ <- stateRef.set(Some(modifiedState))
              _ <- queuedPutEvent.success.complete(false)
              putResponse <- putResponseFiber.joinWithNever
            } yield (putResponse, queuedPutEvent)
          }
      }
    } yield result

    program.map { case (putResponse, queuedEvent) =>
      assert(putResponse._2.contains("\"fanMode\":\"off\""))
      assert(putResponse._2.contains("\"goalBatteriesClosetTemperature\":30.0"))
      assertEquals(putResponse._1, 409)
      assert(putResponse._2.contains("\"startedAt\":\"mockStartupId\""))
      assert(putResponse._2.contains("\"sequence\":22"))
      assertEquals(
        queuedEvent.data,
        (
          Event.Temperature.BatteriesClosetSettingsChanged(
            24.0,
            FanSignal.TurnOn
          )
        )
      )
      assertEquals(
        queuedEvent.revisionToCheck,
        (initial.revision.sequence)
      )
      assertEquals(
        queuedEvent.startupId,
        (initial.revision.startedAt)
      )
    }
  }

  test("returns 503 on PUT directly if state is not initialized") {
    val initial = BatteriesClosetSettings(
      ApiRevision(
        initialState.revision.startupId,
        initialState.revision.batteriesClosetRevision
      ),
      20.0,
      FanMode.Automatic
    )
    val program = for {
      stateRef <- SignallingRef[IO].of[Option[StateRevision]](None)
      formEvents <- Queue.unbounded[IO, FormSubmission]
      result <- HealthStatusManager().use { healthStatusManager =>
        NettyServerBuilder[IO]
          .withHttpWebSocketApp(
            Endpoints.webSocketApp(
              stateRef,
              formEvents,
              healthStatusManager,
              httpConfig
            )
          )
          .bindAny("127.0.0.1")
          .resource
          .use { server =>
            for {
              staleResponse <- httpRequest(
                server.address.getPort,
                "PUT",
                Some(initial.asJson.noSpaces)
              )
            } yield (staleResponse)
          }
      }
    } yield result

    program.map { case (staleResponse) =>
      assertEquals(staleResponse._1, 503)
    }
  }
}
