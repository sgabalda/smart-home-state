package calespiga.executor

import calespiga.ErrorManager
import calespiga.model.Action
import calespiga.model.Event.FeedbackEventData
import calespiga.mqtt.ActionToMqttProducer
import calespiga.mqtt.victron.GridSetpointController
import calespiga.ui.UserInterfaceManager
import cats.effect.IO
import cats.effect.std.Queue
import cats.implicits.catsSyntaxParallelTraverse1
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

trait DirectExecutor {

  def execute(
      actions: Set[Action.Direct]
  ): IO[List[ErrorManager.Error.ExecutionError]]

}

object DirectExecutor {

  final case class Impl(
      uiManager: UserInterfaceManager,
      mqttProducer: ActionToMqttProducer,
      feedbackQueue: Queue[IO, FeedbackEventData],
      gridSetpointController: GridSetpointController
  ) extends DirectExecutor {

    private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

    private def processSingleAction(
        action: Action.Direct
    ): IO[Unit] = {
      action match {
        case Action.SetUIItemValue(item, value) =>
          logger.debug(s"Setting UI item $item to value $value") *>
            uiManager.updateUIItem(item, value)
        case a: Action.SendMqttStringMessage =>
          logger.debug(s"Sending MQTT message: $a") *>
            mqttProducer.actionToMqtt(a)
        case Action.SetGridSetpoint(value, currentValue) =>
          logger.debug(s"Setting Victron grid setpoint goal to $value") *>
            gridSetpointController.setGoal(value, currentValue)
        case Action.SendNotification(id, message, repeatInterval) =>
          logger.debug(
            s"Sending notification: $id, $message, $repeatInterval"
          ) *>
            uiManager.sendNotification(id, message, repeatInterval)
        case Action.SendFeedbackEvent(event) =>
          logger.debug(s"Processing feedback event: $event") *>
            feedbackQueue.offer(event)
      }
    }

    override def execute(
        actions: Set[Action.Direct]
    ): IO[List[ErrorManager.Error.ExecutionError]] =
      actions.toList
        .parTraverse(action =>
          processSingleAction(action).attempt.map((_, action))
        )
        .map {
          _.collect { case (Left(throwable), action) =>
            ErrorManager.Error.ExecutionError(throwable, action)
          }
        }
  }

  def apply(
      uiManager: UserInterfaceManager,
      mqttProducer: ActionToMqttProducer,
      feedbackQueue: Queue[IO, FeedbackEventData],
      gridSetpointController: GridSetpointController
  ): DirectExecutor =
    Impl(uiManager, mqttProducer, feedbackQueue, gridSetpointController)
}
