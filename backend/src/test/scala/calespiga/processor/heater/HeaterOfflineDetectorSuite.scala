package calespiga.processor.heater

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.OfflineOnlineSignal
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import calespiga.processor.utils.OfflineDetector
import java.time.Instant
import munit.FunSuite

class HeaterOfflineDetectorSuite extends FunSuite {
  val config = ProcessorConfigHelper.offlineDetectorConfig
  val id = "heater"
  val statusItem = "HeaterStatusItem"
  val now = Instant.parse("2023-08-17T10:00:00Z")

  val detector = HeaterOfflineDetector(config, id, statusItem)

  test("HeaterTemperatureMeasured sets online and schedules offline") {
    val state = State()
    val event = Event.Heater.HeaterTemperatureMeasured(25.0)
    val (newState, actions) = detector.process(state, event, now)
    val expectedActions = Set(
      Action.SetUIItemValue(statusItem, config.onlineText),
      Action.Delayed(
        id + OfflineDetector.ID_SUFFIX,
        Action.SendFeedbackEvent(
          Event.System.OfflineDetected(id + OfflineDetector.ID_SUFFIX)
        ),
        config.timeoutDuration
      )
    )
    assertEquals(newState.heater.online, Some(OfflineOnlineSignal.Online))
    assertEquals(actions, expectedActions)
  }

  test("HeaterPowerStatusReported sets online and schedules offline") {
    val state = State()
    val event = Event.Heater.HeaterPowerStatusReported(
      calespiga.model.HeaterSignal.Power500
    )
    val (newState, actions) = detector.process(state, event, now)
    val expectedActions = Set(
      Action.SetUIItemValue(statusItem, config.onlineText),
      Action.Delayed(
        id + OfflineDetector.ID_SUFFIX,
        Action.SendFeedbackEvent(
          Event.System.OfflineDetected(id + OfflineDetector.ID_SUFFIX)
        ),
        config.timeoutDuration
      )
    )
    assertEquals(newState.heater.online, Some(OfflineOnlineSignal.Online))
    assertEquals(actions, expectedActions)
  }

  test("StartupEvent only schedules offline, does not set online") {
    val state = State()
    val event = Event.System.StartupEvent
    val (newState, actions) = detector.process(state, event, now)
    val expectedActions: Set[Action] = Set(
      Action.Delayed(
        id + OfflineDetector.ID_SUFFIX,
        Action.SendFeedbackEvent(
          Event.System.OfflineDetected(id + OfflineDetector.ID_SUFFIX)
        ),
        config.timeoutDuration
      )
    )
    assertEquals(newState, state)
    assertEquals(actions, expectedActions)
  }

  test("Unrelated event does nothing") {
    val state = State()
    val event = Event.Temperature.BatteryClosetTemperatureMeasured(0.0)
    val (newState, actions) = detector.process(state, event, now)
    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test("OfflineDetected records the heater controller as offline") {
    val (newState, _) = detector.process(
      State(),
      Event.System.OfflineDetected(id + OfflineDetector.ID_SUFFIX),
      now
    )

    assertEquals(newState.heater.online, Some(OfflineOnlineSignal.Offline))
  }
}
