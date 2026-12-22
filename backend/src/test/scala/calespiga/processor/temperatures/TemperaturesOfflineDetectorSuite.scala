package calespiga.processor.temperatures

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.OfflineOnlineSignal
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import calespiga.processor.utils.OfflineDetector
import java.time.Instant
import munit.FunSuite

class TemperaturesOfflineDetectorSuite extends FunSuite {
  val config = ProcessorConfigHelper.offlineDetectorConfig
  val id = "temperatures"
  val statusItem = "TemperaturesStatusItem"
  val now = Instant.parse("2023-08-17T10:00:00Z")

  val detector = TemperaturesOfflineDetector(config, id, statusItem)

  test("BatteryClosetTemperatureMeasured sets online and schedules offline") {
    val state = State()
    val event = Event.Temperature.BatteryClosetTemperatureMeasured(25.0)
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
    assertEquals(newState.temperatures.online, Some(OfflineOnlineSignal.Online))
    assertEquals(actions, expectedActions)
  }

  test("ElectronicsTemperatureMeasured sets online and schedules offline") {
    val state = State()
    val event = Event.Temperature.ElectronicsTemperatureMeasured(30.0)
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
    assertEquals(newState.temperatures.online, Some(OfflineOnlineSignal.Online))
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
    val event = Event.Heater.HeaterPowerStatusReported(
      calespiga.model.HeaterSignal.Power500
    )
    val (newState, actions) = detector.process(state, event, now)
    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test("OfflineDetected records the temperature controller as offline") {
    val (newState, _) = detector.process(
      State(),
      Event.System.OfflineDetected(id + OfflineDetector.ID_SUFFIX),
      now
    )

    assertEquals(
      newState.temperatures.online,
      Some(OfflineOnlineSignal.Offline)
    )
  }
}
