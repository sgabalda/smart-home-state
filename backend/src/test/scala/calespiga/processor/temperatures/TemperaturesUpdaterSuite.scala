package calespiga.processor.temperatures

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import com.softwaremill.quicklens.*
import java.time.Instant
import munit.FunSuite
import scala.concurrent.duration.*

class TemperaturesUpdaterSuite extends FunSuite {

  val dummyConfig = ProcessorConfigHelper.temperaturesItemsConfig
  val updater = TemperaturesUpdater(dummyConfig)
  val now = Instant.parse("2023-08-17T10:00:00Z")

  test("SystemStartup emits action to set goal temperature if present") {
    val temp = 21.5
    val state =
      State().modify(_.temperatures.goalBatteriesClosetTemperature).setTo(temp)
    val event = Event.System.StartupEvent
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState, state)
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(
          dummyConfig.externalTemperatureItem,
          temp.toString
        )
      )
    )
  }

  test("GoalTemperatureChanged updates state and emits no action") {
    val temp = 22.2
    val state = State()
    val event = Event.Temperature.GoalTemperatureChanged(temp)
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState.temperatures.goalBatteriesClosetTemperature, temp)
    assertEquals(actions, Set.empty)
  }

  test("BatteryClosetTemperatureMeasured updates state and emits action") {
    val temp = 19.0
    val state = State()
    val event = Event.Temperature.BatteryClosetTemperatureMeasured(temp)
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState.temperatures.batteriesClosetTemperature, Some(temp))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(
          dummyConfig.batteryClosetTemperatureItem,
          temp.toString
        )
      )
    )
  }

  test("ElectronicsTemperatureMeasured updates state and emits action") {
    val temp = 28.3
    val state = State()
    val event = Event.Temperature.ElectronicsTemperatureMeasured(temp)
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState.temperatures.electronicsTemperature, Some(temp))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(
          dummyConfig.electronicsTemperatureItem,
          temp.toString
        )
      )
    )
  }

  test(
    "ElectronicsTemperatureMeasured emits notification if under lower threshold"
  ) {
    val temp = 4.0
    val state = State()
    val event = Event.Temperature.ElectronicsTemperatureMeasured(temp)
    val (_, actions) = updater.process(state, event, now)
    assert(actions.find {
      case Action.SendNotification(id, msg, repeat)
          if id.endsWith(
            TemperaturesUpdater.LOW_TEMPERATURE_NOTIFICATION_ID_SUFFIX
          )
            && msg.contains("Electrònica")
            && repeat.contains(2.hours) =>
        true
      case _ => false
    }.isDefined)

  }

  test(
    "ElectronicsTemperatureMeasured emits notification if above high threshold"
  ) {
    val temp = 44.0
    val state = State()
    val event = Event.Temperature.ElectronicsTemperatureMeasured(temp)
    val (_, actions) = updater.process(state, event, now)
    assert(actions.find {
      case Action.SendNotification(id, msg, repeat)
          if id.endsWith(
            TemperaturesUpdater.HIGH_TEMPERATURE_NOTIFICATION_ID_SUFFIX
          )
            && msg.contains("Electrònica")
            && repeat.contains(2.hours) =>
        true
      case _ => false
    }.isDefined)
  }

  test("ExternalTemperatureMeasured updates state and emits action") {
    val temp = 15.7
    val state = State()
    val event = Event.Temperature.ExternalTemperatureMeasured(temp)
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState.temperatures.externalTemperature, Some(temp))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(
          dummyConfig.externalTemperatureItem,
          temp.toString
        )
      )
    )
  }

  test("Unrelated event does not update state or emit action") {
    val state = State()
    val event = Event.Heater.HeaterPowerStatusReported(
      calespiga.model.HeaterSignal.Power500
    )
    val (newState, actions) = updater.process(state, event, now)
    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test(
    "BatteriesClosetSettingsChanged updates and publishes the goal temperature"
  ) {
    val goalTemperature = 23.5
    val event = Event.Temperature.BatteriesClosetSettingsChanged(
      goalTemperature,
      calespiga.model.FanSignal.TurnOn
    )
    val (newState, actions) = updater.process(State(), event, now)

    assertEquals(
      newState.temperatures.goalBatteriesClosetTemperature,
      goalTemperature
    )
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(
          dummyConfig.goalTemperatureItem,
          goalTemperature.toString
        )
      )
    )
  }
}
