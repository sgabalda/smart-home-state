package calespiga.processor.power

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import com.softwaremill.quicklens.*
import java.time.Instant
import munit.FunSuite

class ACOutFrequencyProcessorSuite extends FunSuite {

  private val item = "power/acOutFrequency"
  private val processor = ACOutFrequencyProcessor(item)
  private val now = Instant.parse("2026-12-01T00:00:00Z")

  test("AC out frequency event updates state and OpenHAB item") {
    val frequency = 50.123f
    val (newState, actions) = processor.process(
      State(),
      Event.Victron.ACOutFrequencyReported(frequency),
      now
    )

    assertEquals(
      newState.powerManagement.acOutFrequency,
      Some(frequency)
    )
    assertEquals(
      newState.powerManagement.acOutFrequencyLastUpdate,
      Some(now)
    )
    assertEquals(
      actions,
      Set[Action](Action.SetUIItemValue(item, f"$frequency%.2f"))
    )
  }

  test("non-finite AC out frequency is ignored") {
    val state = State()
    val (newState, actions) = processor.process(
      state,
      Event.Victron.ACOutFrequencyReported(Float.NaN),
      now
    )

    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test("startup clears the saved AC out frequency") {
    val state = State()
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(50f))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now))
    val (newState, actions) =
      processor.process(state, Event.System.StartupEvent, now)

    assertEquals(newState.powerManagement.acOutFrequency, None)
    assertEquals(newState.powerManagement.acOutFrequencyLastUpdate, None)
    assertEquals(actions, Set[Action](Action.SetUIItemValue(item, "-")))
  }
}
