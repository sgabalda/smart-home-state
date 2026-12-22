package calespiga.http

import calespiga.HealthStatusManager
import calespiga.model.FanSignal
import calespiga.model.HeaterSignal
import calespiga.model.OfflineOnlineSignal
import calespiga.model.State
import calespiga.shared.ServerMessage
import calespiga.shared.SystemStatus
import cats.effect.IO
import cats.effect.std.Queue
import cats.effect.testkit.TestControl
import fs2.concurrent.SignallingRef
import munit.CatsEffectSuite
import org.http4s.netty.server.NettyServerBuilder
import scala.concurrent.duration.*

final class EndpointsSuite extends CatsEffectSuite {
  test(
    "WebSocket emits a snapshot first and full updates when shared state changes"
  ) {
    val initialState = State()
    val updatedState = State(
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

    SignallingRef[IO].of[Option[State]](Some(initialState)).flatMap { ref =>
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
    val initialState = State()
    val sameStatusState = State(
      powerManagement = State.PowerManagement(
        production = State.PowerProduction(powerAvailable = Some(1200.0f))
      )
    )
    val updatedState = State(
      powerManagement = State.PowerManagement(
        production = State.PowerProduction(powerProduced = Some(2100.0f))
      )
    )

    val program =
      SignallingRef[IO].of[Option[State]](Some(initialState)).flatMap { ref =>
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
    val firstUpdate = State(
      powerManagement = State.PowerManagement(
        production = State.PowerProduction(powerProduced = Some(1000.0f))
      )
    )
    val latestUpdate = State(
      powerManagement = State.PowerManagement(
        production = State.PowerProduction(powerProduced = Some(2200.0f))
      )
    )

    val program =
      SignallingRef[IO].of[Option[State]](Some(State())).flatMap { ref =>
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
    val program =
      SignallingRef[IO].of[Option[State]](Some(State())).flatMap { ref =>
        HealthStatusManager().use { healthStatusManager =>
          NettyServerBuilder[IO]
            .withHttpWebSocketApp(
              Endpoints.webSocketApp(ref, healthStatusManager, 0.seconds)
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
      }

    program.map(statusLine =>
      assertEquals(statusLine, "HTTP/1.1 101 Switching Protocols")
    )
  }
}
