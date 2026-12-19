package calespiga.mqtt.victron

import cats.effect.IO
import cats.effect.Ref
import cats.effect.Resource
import cats.effect.ResourceIO
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import scala.concurrent.duration.FiniteDuration

trait GridSetpointController {
  def setGoal(value: Float, currentValue: Option[Float]): IO[Unit]
}

object GridSetpointController {

  private final case class ControllerState(
      goal: Option[Float] = None,
      lastPublishedValue: Option[Float] = None
  )

  private final class Impl(
      publish: Float => IO[Unit],
      stepWatts: Float,
      stepInterval: FiniteDuration,
      state: Ref[IO, ControllerState]
  ) extends GridSetpointController {

    private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

    private def nextStep(current: Float, goal: Float): Float =
      if (goal > current) math.min(goal, current + stepWatts)
      else math.max(goal, current - stepWatts)

    private def advance: IO[Unit] =
      state.get.flatMap {
        case ControllerState(Some(goal), Some(current)) if current != goal =>
          val next = nextStep(current, goal)
          publish(next).attempt.flatMap {
            case Right(_) =>
              state.update(_.copy(lastPublishedValue = Some(next)))
            case Left(error) =>
              logger.error(error)(
                s"Failed to publish grid setpoint ramp step $next toward $goal"
              )
          }
        case _ => IO.unit
      }

    def run: IO[Unit] =
      IO.sleep(stepInterval) *> advance *> IO.defer(run)

    override def setGoal(value: Float, currentValue: Option[Float]): IO[Unit] =
      if (!value.isFinite)
        IO.raiseError(
          new IllegalArgumentException("Grid setpoint must be a finite number")
        )
      else
        state.update { previous =>
          val startingValue = previous.lastPublishedValue
            .orElse(currentValue.filter(_.isFinite))
            .getOrElse(value)
          previous.copy(
            goal = Some(value),
            lastPublishedValue = Some(startingValue)
          )
        }
    // in finish, explicitly set the final goal on a single step. This is deliberated,
    // so then the ramp is done by the inverter itself but the goal is respected.
    def finish: IO[Unit] =
      state.get.flatMap {
        case ControllerState(Some(goal), Some(lastPublished))
            if goal != lastPublished =>
          publish(goal) *>
            state.update(_.copy(lastPublishedValue = Some(goal)))
        case _ => IO.unit
      }
  }

  def apply(
      victronManager: VictronManager,
      stepWatts: Float,
      stepInterval: FiniteDuration
  ): ResourceIO[GridSetpointController] =
    for {
      _ <- Resource.eval(
        IO.raiseUnless(stepWatts.isFinite && stepWatts > 0f)(
          new IllegalArgumentException(
            "Grid setpoint ramp step watts must be finite and greater than zero"
          )
        )
      )
      _ <- Resource.eval(
        IO.raiseUnless(stepInterval.length > 0)(
          new IllegalArgumentException(
            "Grid setpoint ramp step interval must be greater than zero"
          )
        )
      )
      state <- Resource.eval(Ref.of[IO, ControllerState](ControllerState()))
      controller = new Impl(
        victronManager.setGridSetpoint,
        stepWatts,
        stepInterval,
        state
      )
      _ <- Resource.make(controller.run.start) { worker =>
        worker.cancel *> controller.finish
      }
    } yield controller
}
