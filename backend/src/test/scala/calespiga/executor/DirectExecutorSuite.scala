package calespiga.executor

import calespiga.ErrorManager
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.FeedbackEventData
import calespiga.mqtt.ActionToMqttProducer
import calespiga.mqtt.ActionToMqttProducerStub
import calespiga.mqtt.victron.GridSetpointController
import calespiga.ui.UserInterfaceManager
import calespiga.ui.UserInterfaceManagerStub
import cats.effect.IO
import cats.effect.std.Queue
import munit.CatsEffectSuite
import scala.concurrent.duration.*

class DirectExecutorSuite extends CatsEffectSuite {

  private def stubGridSetpointController(
      setGoalStub: (Float, Option[Float]) => IO[Unit] = (_, _) => IO.unit
  ): GridSetpointController =
    new GridSetpointController {
      override def setGoal(
          value: Float,
          currentValue: Option[Float]
      ): IO[Unit] = setGoalStub(value, currentValue)
    }

  def createDirectExecutor(
      uiManager: UserInterfaceManager = UserInterfaceManagerStub(),
      actionToMqtt: ActionToMqttProducer = ActionToMqttProducerStub(),
      queue: IO[Queue[IO, FeedbackEventData]] =
        Queue.unbounded[IO, FeedbackEventData],
      gridSetpointController: GridSetpointController =
        stubGridSetpointController()
  ): IO[DirectExecutor] =
    for {
      q <- queue
    } yield DirectExecutor(uiManager, actionToMqtt, q, gridSetpointController)

  test("Executor should request to the APIClient on SetOpenHabItemValue") {

    val item = "TestItem"
    val value = "TestValue"

    for {
      called <- IO.ref(false)
      uiManager = UserInterfaceManagerStub(
        updateUIItemStub = (_: String, _: String) => called.set(true)
      )
      executor <- createDirectExecutor(uiManager = uiManager)
      _ <- executor.execute(Set(Action.SetUIItemValue(item, value)))
      calledValue <- called.get
    } yield {
      assertEquals(calledValue, true, "APIClient was not called")
    }
  }

  test("Executor should return an error on failure of SetOpenHabItemValue") {

    val item = "TestItem"
    val value = "TestValue"

    val error = new Exception("API error")
    val action = Action.SetUIItemValue(item, value)

    createDirectExecutor(
      UserInterfaceManagerStub(
        updateUIItemStub = (_: String, _: String) => IO.raiseError(error)
      )
    ).flatMap(_.execute(Set(action)).map {
      case List(ErrorManager.Error.ExecutionError(throwable, act)) =>
        assertEquals(throwable, error, "The throwable was not propagated")
        assertEquals(act, action, "The action was not propagated")
      case _ => fail("The error was not propagated")
    })

  }

  test("Executor should return no error on success of SetOpenHabItemValue") {

    val item = "TestItem"
    val value = "TestValue"

    val action = Action.SetUIItemValue(item, value)

    createDirectExecutor(
      UserInterfaceManagerStub(
        updateUIItemStub = (_: String, _: String) => IO.unit
      )
    ).flatMap(_.execute(Set(action)).map {
      case _ :: _ => fail("The error was not propagated")
      case Nil    => // No error, as expected
    })
  }

  test(
    "Executor should request to the ActionToMqttProducer on SendMqttStringMessage"
  ) {

    val action = Action.SendMqttStringMessage(
      topic = "TestTopic",
      message = "TestMessage"
    )

    for {
      called <- IO.ref(false)
      actionToMqtt = ActionToMqttProducerStub(
        actionToMqttStub = (_: Action.SendMqttStringMessage) => called.set(true)
      )
      executor <- createDirectExecutor(actionToMqtt = actionToMqtt)
      _ <- executor.execute(Set(action))
      calledValue <- called.get
    } yield {
      assertEquals(calledValue, true, "ActionToMqttProducer was not called")
    }
  }

  test("Executor should return an error on failure of SendMqttStringMessage") {

    val error = new Exception("Mqtt error")
    val action = Action.SendMqttStringMessage(
      topic = "TestTopic",
      message = "TestMessage"
    )

    createDirectExecutor(
      actionToMqtt = ActionToMqttProducerStub(
        actionToMqttStub =
          (_: Action.SendMqttStringMessage) => IO.raiseError(error)
      )
    ).flatMap(_.execute(Set(action)).map {
      case List(ErrorManager.Error.ExecutionError(throwable, act)) =>
        assertEquals(throwable, error, "The throwable was not propagated")
        assertEquals(act, action, "The action was not propagated")
      case _ => fail("The error was not propagated")
    })
  }

  test("Executor should return no error on success of SendMqttStringMessage") {

    val action = Action.SendMqttStringMessage(
      topic = "TestTopic",
      message = "TestMessage"
    )

    createDirectExecutor(
      actionToMqtt = ActionToMqttProducerStub(
        actionToMqttStub = (_: Action.SendMqttStringMessage) => IO.unit
      )
    ).flatMap(_.execute(Set(action)).map {
      case _ :: _ => fail("The error was not propagated")
      case Nil    => // No error, as expected
    })
  }

  test("Executor should set the grid setpoint goal for SetGridSetpoint") {
    val action = Action.SetGridSetpoint(500f, Some(200f))

    for {
      receivedValue <- IO.ref(Option.empty[(Float, Option[Float])])
      gridSetpointController = stubGridSetpointController((value, current) =>
        receivedValue.set(Some((value, current)))
      )
      executor <- createDirectExecutor(
        gridSetpointController = gridSetpointController
      )
      errors <- executor.execute(Set(action))
      actualValue <- receivedValue.get
    } yield {
      assertEquals(errors, Nil)
      assertEquals(actualValue, Some((500f, Some(200f))))
    }
  }

  test("Executor reports errors from requesting a grid setpoint goal") {
    val error = new Exception("Grid setpoint controller error")
    val action = Action.SetGridSetpoint(500f)
    val gridSetpointController =
      stubGridSetpointController((_, _) => IO.raiseError(error))

    createDirectExecutor(gridSetpointController = gridSetpointController)
      .flatMap(_.execute(Set(action)))
      .map {
        case List(ErrorManager.Error.ExecutionError(throwable, act)) =>
          assertEquals(throwable, error)
          assertEquals(act, action)
        case _ => fail("The error was not propagated")
      }
  }

  test(
    "Executor should call sendNotification on UserInterfaceManager for SendNotification action"
  ) {
    val notificationId = "notif-123"
    val message = "Test notification"
    val repeatInterval = Some(5.minutes)
    for {
      called <- IO.ref(Option.empty[(String, String, Option[FiniteDuration])])
      uiManager = UserInterfaceManagerStub(
        sendNotificationStub =
          (id: String, msg: String, repeat: Option[FiniteDuration]) =>
            called.set(Some((id, msg, repeat)))
      )
      executor <- createDirectExecutor(uiManager = uiManager)
      _ <- executor.execute(
        Set(Action.SendNotification(notificationId, message, repeatInterval))
      )
      calledValue <- called.get
    } yield {
      assertEquals(
        calledValue,
        Some((notificationId, message, repeatInterval)),
        "sendNotification was not called with the correct parameters"
      )
    }
  }

  test(
    "Executor should offer the inner FeedbackEventData to the queue on SendFeedbackEvent"
  ) {
    val feedbackEvent = Event.InfraredStove.InfraredStoveManualTimeExpired
    val action = Action.SendFeedbackEvent(feedbackEvent)

    for {
      queue <- Queue.unbounded[IO, FeedbackEventData]
      executor <- createDirectExecutor(queue = IO.pure(queue))
      _ <- executor.execute(Set(action))
      received <- queue.tryTake
    } yield {
      assertEquals(
        received,
        Some(feedbackEvent),
        "FeedbackEventData was not offered to the queue"
      )
    }
  }
}
