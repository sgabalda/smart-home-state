package calespiga.processor.power

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import com.softwaremill.quicklens.*
import java.time.Instant
import java.time.ZoneId
import munit.CatsEffectSuite

class GridSetpointProcessorSuite extends CatsEffectSuite {

  private val item = "power/gridSetpoint"
  private val processor = GridSetpointProcessor(item)
  private val now = Instant.parse("2026-12-01T00:00:00Z")

  test("grid setpoint event updates state and OpenHAB item") {
    val (newState, actions) = processor.process(
      State(),
      Event.Victron.GridSetpointReported(500f),
      now
    )

    assertEquals(newState.powerManagement.gridSetpoint, Some(500f))
    assertEquals(actions, Set[Action](Action.SetUIItemValue(item, "500")))
  }

  test("startup resumes a saved goal from the last reported setpoint") {
    val state = State()
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(900f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(1200f))

    val (newState, actions) =
      processor.process(state, Event.System.StartupEvent, now)

    assertEquals(newState.powerManagement.gridSetpoint, None)
    assertEquals(newState.powerManagement.gridSetpointGoal, Some(1200f))
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(item, "-"),
        Action.SetGridSetpoint(1200f, Some(900f))
      )
    )
  }

  test("startup does not restart a goal already reached") {
    val state = State()
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(1200f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(1200f))

    val (_, actions) =
      processor.process(state, Event.System.StartupEvent, now)

    assertEquals(actions, Set[Action](Action.SetUIItemValue(item, "-")))
  }

  test("non-finite grid setpoint is ignored") {
    val state = State()
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(300f))
    val (newState, actions) = processor.process(
      state,
      Event.Victron.GridSetpointReported(Float.NaN),
      now
    )

    assertEquals(newState, state)
    assertEquals(actions, Set.empty)
  }

  test("startup clears the saved grid setpoint") {
    val state = State()
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(500f))
    val (newState, actions) =
      processor.process(state, Event.System.StartupEvent, now)

    assertEquals(newState.powerManagement.gridSetpoint, None)
    assertEquals(actions, Set[Action](Action.SetUIItemValue(item, "-")))
  }

  test("power processor wires grid setpoint updates") {
    val powerProcessor = PowerProcessor(
      ProcessorConfigHelper.powerProcessorConfig,
      ZoneId.of("UTC"),
      Set.empty
    )

    powerProcessor
      .process(State(), Event.Victron.GridSetpointReported(500f), now)
      .map { case (newState, actions) =>
        assertEquals(newState.powerManagement.gridSetpoint, Some(500f))
        assert(actions.contains(Action.SetUIItemValue(item, "500")))
      }
  }
}
