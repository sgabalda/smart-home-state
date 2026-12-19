package calespiga.mqtt.victron

import cats.effect.IO
import cats.effect.Ref
import cats.effect.testkit.TestControl
import munit.CatsEffectSuite
import scala.concurrent.duration.*

class GridSetpointControllerSuite extends CatsEffectSuite {

  private def stubVictronManager(
      published: Ref[IO, List[Float]]
  ): VictronManager =
    new VictronManager {
      override def inputEventsStream =
        fs2.Stream.empty

      override def setGridSetpoint(value: Float): IO[Unit] =
        published.update(_ :+ value)
    }

  test("ramps toward the requested setpoint in bounded steps") {
    val program = for {
      published <- Ref.of[IO, List[Float]](Nil)
      result <- GridSetpointController(
        stubVictronManager(published),
        stepWatts = 300f,
        stepInterval = 10.millis
      ).use { controller =>
        controller.setGoal(900f, Some(0f)) *>
          IO.sleep(31.millis) *>
          published.get
      }
    } yield assertEquals(result, List(300f, 600f, 900f))

    TestControl.executeEmbed(program)
  }

  test("a new target replaces the pending goal from the last published step") {
    val program = for {
      published <- Ref.of[IO, List[Float]](Nil)
      result <- GridSetpointController(
        stubVictronManager(published),
        stepWatts = 300f,
        stepInterval = 50.millis
      ).use { controller =>
        controller.setGoal(1200f, Some(0f)) *>
          IO.sleep(51.millis) *>
          controller.setGoal(0f, Some(900f)) *>
          IO.sleep(51.millis) *>
          published.get
      }
    } yield assertEquals(result, List(300f, 0f))

    TestControl.executeEmbed(program)
  }

  test("finishes the ramp at the latest goal when the resource is released") {
    val program = for {
      published <- Ref.of[IO, List[Float]](Nil)
      _ <- GridSetpointController(
        stubVictronManager(published),
        stepWatts = 300f,
        stepInterval = 1.hour
      ).use(_.setGoal(1200f, Some(0f)))
      result <- published.get
    } yield assertEquals(result, List(1200f))

    TestControl.executeEmbed(program)
  }
}
