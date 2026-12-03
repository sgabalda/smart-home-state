package calespiga.processor.power

import calespiga.config.PowerAvailableProcessorConfig
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import com.softwaremill.quicklens.*
import java.time.Instant
import munit.FunSuite
import scala.concurrent.duration.*

class PowerAvailableProcessorSuite extends FunSuite {

  val dummyConfig = PowerAvailableProcessorConfig(
    periodAlarmWithError = 5.minutes,
    periodAlarmNoProduction = 10.hours,
    acOutFrequencyMaxAge = 5.minutes,
    maxPowerAvailable = 10000f,
    powerAvailableItem = "PowerAvailableItem",
    powerProducedItem = "PowerProducedItem",
    powerDiscardedItem = "PowerDiscardedItem",
    homeConsumptionItem = "HomeConsumptionItem",
    powerFromNetworkItem = "PowerFromNetworkItem",
    readingsStatusItem = "PowerReadingsStatusItem"
  )
  val processor =
    PowerAvailableProcessor(dummyConfig, java.time.ZoneId.of("UTC"))
  val now = Instant.parse("2023-08-17T10:00:00Z")

  private def stateWithFrequency(frequency: Float): State =
    State()
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(frequency))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now))

  test(
    "SunnyBoyProducedPower updates production state using stored frequency"
  ) {
    val powerProduced = 75.3f
    val state = stateWithFrequency(51f)
    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (newState, _) = processor.process(state, event, now)

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(powerProduced)
    )
    assertEquals(
      newState.powerManagement.production.powerProduced,
      Some(powerProduced)
    )
    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      Some(0f)
    )
    assertEquals(newState.powerManagement.production.linesPower, List.empty)
    assertEquals(newState.powerManagement.production.lastUpdate, Some(now))
    assertEquals(
      newState.powerManagement.production.lastProducedPower,
      Some(now)
    )
    assertEquals(newState.powerManagement.homeConsumption, None)
    assertEquals(newState.powerManagement.powerFromNetwork, None)
  }

  test(
    "Victron home consumption updates the state and UI"
  ) {
    val (newState, actions) = processor.process(
      State(),
      Event.Victron.HomeConsumptionPower(640f),
      now
    )

    assertEquals(newState.powerManagement.homeConsumption, Some(640f))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(dummyConfig.homeConsumptionItem, "640")
      )
    )
  }

  test(
    "Victron grid power updates the state and UI"
  ) {
    val (newState, actions) = processor.process(
      State(),
      Event.Victron.GridPowerReported(20f),
      now
    )

    assertEquals(newState.powerManagement.powerFromNetwork, Some(20f))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(dummyConfig.powerFromNetworkItem, "20")
      )
    )
  }

  test(
    "production reading waits for a frequency and ignores legacy power events"
  ) {
    val state = State()
    val (_, noFrequencyActions) = processor.process(
      state,
      Event.Victron.SunnyBoyProducedPower(100f),
      now
    )
    val (legacyHomeState, legacyHomeActions) = processor.process(
      state,
      Event.Power.HomeConsumptionPowerReported(100f),
      now
    )
    val (legacyStatusState, legacyStatusActions) = processor.process(
      state,
      Event.Power.PowerStatusReported(
        None,
        homeConsumption = 100f,
        powerFromNetwork = 10f
      ),
      now
    )

    assertEquals(noFrequencyActions, Set.empty)
    assertEquals(legacyHomeState, state)
    assertEquals(legacyHomeActions, Set.empty)
    assertEquals(legacyStatusState, state)
    assertEquals(legacyStatusActions, Set.empty)
  }

  test(
    "SunnyBoy production estimates available and discarded power from frequency"
  ) {
    val state = stateWithFrequency(51.5f)
    val (_, actions) = processor.process(
      state,
      Event.Victron.SunnyBoyProducedPower(1000f),
      now
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerAvailableItem, "2000")
      )
    )
    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerDiscardedItem, "1000")
      )
    )
  }

  test(
    "SunnyBoy production caps estimated available power at the configured maximum"
  ) {
    val state = stateWithFrequency(51.5f)
    val cappedProcessor = PowerAvailableProcessor(
      dummyConfig.copy(maxPowerAvailable = 1500f),
      java.time.ZoneId.of("UTC")
    )
    val (newState, _) = cappedProcessor.process(
      state,
      Event.Victron.SunnyBoyProducedPower(1000f),
      now
    )

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(1500f)
    )
    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      Some(500f)
    )
  }

  test("AC frequency event recalculates an already stored production reading") {
    val state = State()
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(1000f))
    val (newState, actions) = processor.process(
      state,
      Event.Victron.ACOutFrequencyReported(51.5f),
      now
    )

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(2000f)
    )
    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      Some(1000f)
    )
    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerAvailableItem, "2000")
      )
    )
  }

  test("stale AC frequency ignores a new production reading") {
    val staleTimestamp = now.minusSeconds(6.minutes.toSeconds)
    val state = State()
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(51f))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(staleTimestamp))
    val (newState, actions) = processor.process(
      state,
      Event.Victron.SunnyBoyProducedPower(1000f),
      now
    )

    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test("discarded power is never negative") {
    val lowMaximumProcessor = PowerAvailableProcessor(
      dummyConfig.copy(maxPowerAvailable = 3000f),
      java.time.ZoneId.of("UTC")
    )
    val state = stateWithFrequency(52f)
    val (newState, _) = lowMaximumProcessor.process(
      state,
      Event.Victron.SunnyBoyProducedPower(3500f),
      now
    )

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(3000f)
    )
    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      Some(0f)
    )
  }

  test(
    "SunnyBoyProducedPower with zero power does not update lastProducedPower"
  ) {
    val powerProduced = 0.0f
    val previousTimestamp = Instant.parse("2023-08-17T09:00:00Z")
    val state = stateWithFrequency(51f)
      .modify(_.powerManagement.production.lastProducedPower)
      .setTo(Some(previousTimestamp))

    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (newState, _) = processor.process(state, event, now)

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(0f)
    )
    assertEquals(
      newState.powerManagement.production.powerProduced,
      Some(powerProduced)
    )
    assertEquals(newState.powerManagement.production.lastUpdate, Some(now))
    assertEquals(
      newState.powerManagement.production.lastProducedPower,
      Some(previousTimestamp),
      "lastProducedPower should not be updated when power is 0"
    )
  }

  test(
    "SunnyBoyProducedPower emits actions to update UI items with correct item names"
  ) {
    val powerProduced = 75.3f
    val state = stateWithFrequency(51f)
    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (_, actions) = processor.process(state, event, now)

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.powerAvailableItem,
          f"$powerProduced%.0f"
        )
      ),
      "Should set powerAvailableItem"
    )

    assert(
      actions.contains(
        Action
          .SetUIItemValue(dummyConfig.powerProducedItem, f"$powerProduced%.0f")
      ),
      "Should set powerProducedItem"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.powerDiscardedItem,
          "0"
        )
      ),
      "Should set powerDiscardedItem"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.readingsStatusItem,
          PowerAvailableProcessor.STATUS_OK
        )
      ),
      "Should set readingsStatusItem to OK"
    )
    assertEquals(
      actions.count {
        case Action.SetUIItemValue(_, _) => true; case _ => false
      },
      4,
      "Should emit exactly 4 UI update actions"
    )
  }

  test(
    "SunnyBoyProducedPower with power > 0 emits delayed action for no production notification"
  ) {
    val powerProduced = 75.3f
    val state = stateWithFrequency(51f)
    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (_, actions) = processor.process(state, event, now)

    val delayedAction = actions.find {
      case Action.Delayed(id, _, delay)
          if id == PowerAvailableProcessor.ALERT_NO_PRODUCTION_IN_HOURS_ID
            && delay == dummyConfig.periodAlarmNoProduction =>
        true
      case _ => false
    }

    assert(
      delayedAction.isDefined,
      s"Should contain delayed action with id ${PowerAvailableProcessor.ALERT_NO_PRODUCTION_IN_HOURS_ID} " +
        s"and delay ${dummyConfig.periodAlarmNoProduction} when power > 0"
    )
  }

  test(
    "SunnyBoyProducedPower with no power does not emit delayed action for no production notification"
  ) {
    val powerProduced = 0.0f
    val state = stateWithFrequency(51f)
    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (_, actions) = processor.process(state, event, now)

    val delayedAction = actions.find {
      case Action.Delayed(id, _, _)
          if id == PowerAvailableProcessor.ALERT_NO_PRODUCTION_IN_HOURS_ID =>
        true
      case _ => false
    }

    assert(
      delayedAction.isEmpty,
      s"Should not contain delayed action with id ${PowerAvailableProcessor.ALERT_NO_PRODUCTION_IN_HOURS_ID} " +
        "when powerAvailable is 0"
    )
  }

  test(
    "StartupEvent resets powerProduction fields to None and updates UI items to 0"
  ) {
    // Start with a state that has power values
    val state = State()
      .modify(_.powerManagement.production.powerAvailable)
      .setTo(Some(100.0f))
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(75.0f))
      .modify(_.powerManagement.production.powerDiscarded)
      .setTo(Some(25.0f))
      .modify(_.powerManagement.production.lastError)
      .setTo(Some(now))

    val event = Event.System.StartupEvent
    val (newState, actions) = processor.process(state, event, now)

    // Check that power fields are reset to None
    assertEquals(
      newState.powerManagement.production.powerAvailable,
      None,
      "powerAvailable should be reset to None"
    )
    assertEquals(
      newState.powerManagement.production.powerProduced,
      None,
      "powerProduced should be reset to None"
    )
    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      None,
      "powerDiscarded should be reset to None"
    )
    assertEquals(
      newState.powerManagement.production.lastError,
      None,
      "lastError should be reset to None"
    )

    // Check that UI items are updated to 0 or OK
    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerAvailableItem, "0")
      ),
      "Should set powerAvailableItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerProducedItem, "0")
      ),
      "Should set powerProducedItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerDiscardedItem, "0")
      ),
      "Should set powerDiscardedItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.readingsStatusItem,
          PowerAvailableProcessor.STATUS_OK
        )
      ),
      "Should set readingsStatusItem to OK"
    )

    assertEquals(actions.size, 6, "Should emit exactly 6 UI update actions")
  }

  test(
    "PowerProductionReadingError with no previous error sets lastError and updates UI with temporary error status"
  ) {
    val state = State()
      .modify(_.powerManagement.production.powerAvailable)
      .setTo(Some(100.0f))
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(75.0f))
      .modify(_.powerManagement.production.powerDiscarded)
      .setTo(Some(25.0f))
    val event = Event.Power.PowerProductionReadingError
    val (newState, actions) = processor.process(state, event, now)

    assertEquals(
      newState.powerManagement.production.lastError,
      Some(now),
      "lastError should be set to current timestamp"
    )

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      None,
      "powerAvailable should be set to None"
    )

    assertEquals(
      newState.powerManagement.production.powerProduced,
      None,
      "powerProduced should be set to None"
    )

    assertEquals(
      newState.powerManagement.production.powerDiscarded,
      None,
      "powerDiscarded should be set to None"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerAvailableItem, "0")
      ),
      "Should set powerAvailableItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerProducedItem, "0")
      ),
      "Should set powerProducedItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(dummyConfig.powerDiscardedItem, "0")
      ),
      "Should set powerDiscardedItem to 0"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.readingsStatusItem,
          PowerAvailableProcessor.STATUS_TEMPORARY_ERROR
        )
      ),
      "Should set readingsStatusItem to temporary error status"
    )

    assertEquals(actions.size, 4, "Should emit exactly 4 UI update actions")
  }

  test(
    "PowerProductionReadingError within alarm period does not send notification"
  ) {
    val errorTimestamp = Instant.parse("2023-08-17T09:57:00Z")
    val state = State()
      .modify(_.powerManagement.production.lastError)
      .setTo(Some(errorTimestamp))

    val event = Event.Power.PowerProductionReadingError
    val (newState, actions) = processor.process(state, event, now)

    assertEquals(
      newState.powerManagement.production.lastError,
      Some(errorTimestamp),
      "lastError should remain unchanged"
    )

    assertEquals(
      actions.size,
      0,
      "Should not emit any actions when error is within alarm period"
    )
  }

  test(
    "PowerProductionReadingError after alarm period sends notification and updates status to continuous error"
  ) {
    val errorTimestamp = Instant.parse("2023-08-17T09:54:59Z")
    val state = State()
      .modify(_.powerManagement.production.lastError)
      .setTo(Some(errorTimestamp))

    val event = Event.Power.PowerProductionReadingError
    val (newState, actions) = processor.process(state, event, now)

    assertEquals(
      newState.powerManagement.production.lastError,
      Some(errorTimestamp),
      "lastError should remain unchanged"
    )

    val notificationAction = actions.find {
      case Action.SendNotification(id, _, _)
          if id == PowerAvailableProcessor.ALERT_READING_ERROR =>
        true
      case _ => false
    }

    assert(
      notificationAction.isDefined,
      s"Should contain notification action with id ${PowerAvailableProcessor.ALERT_READING_ERROR}"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.readingsStatusItem,
          PowerAvailableProcessor.STATUS_CONTINUOUS_ERROR
        )
      ),
      "Should set readingsStatusItem to continuous error status"
    )

    assertEquals(
      actions.size,
      2,
      "Should emit notification and status update actions"
    )
  }

  test(
    "SunnyBoyProducedPower after previous error clears lastError and sets status to OK"
  ) {
    val errorTimestamp = Instant.parse("2023-08-17T09:30:00Z")
    val state = State()
      .modify(_.powerManagement.production.lastError)
      .setTo(Some(errorTimestamp))

    val powerProduced = 75.3f
    val stateWithError = state
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(51f))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now))
    val event = Event.Victron.SunnyBoyProducedPower(powerProduced)
    val (newState, actions) = processor.process(stateWithError, event, now)

    assertEquals(
      newState.powerManagement.production.lastError,
      None,
      "lastError should be cleared after successful reading"
    )

    assertEquals(
      newState.powerManagement.production.powerAvailable,
      Some(powerProduced),
      "powerAvailable should be updated"
    )

    assert(
      actions.contains(
        Action.SetUIItemValue(
          dummyConfig.readingsStatusItem,
          PowerAvailableProcessor.STATUS_OK
        )
      ),
      "Should set readingsStatusItem to OK to indicate recovery from error"
    )
  }
}
