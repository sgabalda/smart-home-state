package calespiga.processor.battery

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import io.circe.parser.decode
import java.time.Instant
import munit.FunSuite

class BatteryProcessorSuite extends FunSuite {

  private val config = ProcessorConfigHelper.processorConfig.battery
  private val processor = BatteryProcessor(config)
  private val now = Instant.parse("2026-12-01T18:00:00Z")

  test("BatteriesGlobalStatus updates battery state and OpenHAB items") {
    val event = Event.Victron.BatteriesGlobalStatus(
      soc = 79f,
      temperature = 17f,
      power = -302f,
      voltage = 53.05f
    )

    val (newState, actions) = processor.process(State(), event, now)

    assertEquals(
      newState.battery,
      State.Battery(
        soc = Some(79f),
        temperature = Some(17f),
        power = Some(-302f),
        voltage = Some(53.05f)
      )
    )
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue(config.socItem, "79.0"),
        Action.SetUIItemValue(config.temperatureItem, "17.0"),
        Action.SetUIItemValue(config.powerItem, "-302.0"),
        Action.SetUIItemValue(config.voltageItem, "53.05")
      )
    )
  }

  test("state documents without battery measurements use empty defaults") {
    assertEquals(decode[State]("{}"), Right(State()))
  }
}
