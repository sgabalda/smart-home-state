package calespiga.http

import calespiga.model.State
import calespiga.shared.ServerMessage
import calespiga.shared.SystemStatus
import cats.effect.IO
import cats.effect.std.Queue
import cats.effect.testkit.TestControl
import fs2.concurrent.SignallingRef
import munit.CatsEffectSuite
import scala.concurrent.duration.*

final class EndpointsSuite extends CatsEffectSuite {
  test(
    "WebSocket emits a snapshot first and full updates when shared state changes"
  ) {
    val initialState = State()
    val updatedState = State(
      powerManagement = State.PowerManagement(
        production = State.PowerProduction(powerProduced = Some(2100.0f))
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
              ServerMessage
                .Snapshot(SystemStatus("Hello from Smart Home State", 0.0)),
              ServerMessage
                .Update(SystemStatus("Hello from Smart Home State", 2100.0))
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
                  ServerMessage
                    .Snapshot(SystemStatus("Hello from Smart Home State", 0.0))
                )
                assertEquals(unchanged, None)
                assertEquals(
                  update,
                  ServerMessage
                    .Update(SystemStatus("Hello from Smart Home State", 2100.0))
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
                  ServerMessage
                    .Snapshot(SystemStatus("Hello from Smart Home State", 0.0))
                )
                assertEquals(beforeDebounce, None)
                assertEquals(
                  update,
                  ServerMessage
                    .Update(SystemStatus("Hello from Smart Home State", 2200.0))
                )
                assertEquals(extraUpdate, None)
              }
            }(_.cancel)
        }
      }

    TestControl.executeEmbed(program)
  }
}
