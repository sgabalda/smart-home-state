package calespiga.processor.power

import calespiga.config.PowerEnergyTodayConfig
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.GridTariff
import calespiga.model.State
import calespiga.model.State.PowerEnergyToday
import com.softwaremill.quicklens.*
import java.time.Instant
import java.time.ZoneId
import munit.FunSuite
import scala.concurrent.duration.*

class PowerEnergyTodayProcessorSuite extends FunSuite {

  private val config = PowerEnergyTodayConfig(
    homeConsumptionItem = "homeEnergy",
    maxHomeConsumptionReadingGap = 3.hours,
    gridConsumedItem = "gridConsumed",
    gridInjectedItem = "gridInjected",
    gridConsumedVallItem = "gridConsumedVall",
    gridConsumedPlaItem = "gridConsumedPla",
    gridConsumedPicItem = "gridConsumedPic",
    gridInjectedVallItem = "gridInjectedVall",
    gridInjectedPlaItem = "gridInjectedPla",
    gridInjectedPicItem = "gridInjectedPic"
  )
  private val zone = ZoneId.of("UTC")
  private val processor = PowerEnergyTodayProcessor(config, zone)

  private def energyString(value: Float): String = f"$value%.3f"

  private def process(
      state: State,
      event: Event.EventData,
      timestamp: String
  ): (State, Set[Action]) =
    processor.process(state, event, Instant.parse(timestamp))

  private def gridPower(power: Float): Event.Victron.GridPowerReported =
    Event.Victron.GridPowerReported(power)

  private def tariffChanged(
      state: State,
      tariff: GridTariff,
      timestamp: String
  ): (State, Set[Action]) =
    process(
      state.modify(_.grid.currentTariff).setTo(Some(tariff)),
      Event.Grid.GridTariffChanged(tariff),
      timestamp
    )

  test(
    "daily home energy integrates the previous power reading and publishes kWh"
  ) {
    val (baselineState, baselineActions) = process(
      State(),
      Event.Victron.HomeConsumptionPower(1200f),
      "2026-11-02T08:00:00Z"
    )
    val (state, actions) = process(
      baselineState,
      Event.Victron.HomeConsumptionPower(2450f),
      "2026-11-02T10:00:00Z"
    )

    assert(
      baselineActions.contains(
        Action.SetUIItemValue("homeEnergy", energyString(0f))
      )
    )
    assertEquals(state.powerManagement.energyToday.homeConsumptionWh, 2400f)
    assertEquals(
      state.powerManagement.energyToday.lastHomeConsumptionPower,
      Some(2450f)
    )
    assertEquals(
      state.powerManagement.energyToday.lastHomeConsumptionPowerUpdate,
      Some(Instant.parse("2026-11-02T10:00:00Z"))
    )
    assertEquals(
      actions,
      Set[Action](Action.SetUIItemValue("homeEnergy", energyString(2.4f)))
    )
  }

  test("home energy caps integration across a gap in readings") {
    val cappedProcessor = PowerEnergyTodayProcessor(
      config.copy(maxHomeConsumptionReadingGap = 30.minutes),
      zone
    )
    val (firstState, _) =
      cappedProcessor.process(
        State(),
        Event.Victron.HomeConsumptionPower(1000f),
        Instant.parse("2026-11-02T08:00:00Z")
      )
    val (state, _) =
      cappedProcessor.process(
        firstState,
        Event.Victron.HomeConsumptionPower(1500f),
        Instant.parse("2026-11-02T10:00:00Z")
      )

    assertEquals(state.powerManagement.energyToday.homeConsumptionWh, 500f)
  }

  test("grid import is split between tariff periods") {
    val initialState =
      State(grid = State.Grid(currentTariff = Some(GridTariff.Vall)))
    val (withInitialReading, _) =
      process(initialState, gridPower(1000f), "2026-11-02T06:00:00Z")
    val (withPlaTariff, _) =
      tariffChanged(withInitialReading, GridTariff.Pla, "2026-11-02T08:00:00Z")
    assertEquals(
      withPlaTariff.powerManagement.energyToday.gridConsumedVallWh,
      2000f
    )
    val (withPicTariff, _) =
      tariffChanged(withPlaTariff, GridTariff.Pic, "2026-11-02T10:00:00Z")
    assertEquals(
      withPicTariff.powerManagement.energyToday.gridConsumedPlaWh,
      2000f
    )
    val (state, actions) =
      process(withPicTariff, gridPower(1000f), "2026-11-02T11:00:00Z")
    val energy = state.powerManagement.energyToday

    assertEqualsDouble(energy.gridConsumedVallWh.toDouble, 2000d, 0.1d)
    assertEqualsDouble(energy.gridConsumedPlaWh.toDouble, 2000d, 0.1d)
    assertEqualsDouble(energy.gridConsumedPicWh.toDouble, 1000d, 0.1d)
    assertEqualsDouble(energy.gridConsumedWh.toDouble, 5000d, 0.1d)
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue("gridConsumed", energyString(5f)),
        Action.SetUIItemValue("gridInjected", energyString(0f)),
        Action.SetUIItemValue("gridConsumedVall", energyString(2f)),
        Action.SetUIItemValue("gridConsumedPla", energyString(2f)),
        Action.SetUIItemValue("gridConsumedPic", energyString(1f)),
        Action.SetUIItemValue("gridInjectedVall", energyString(0f)),
        Action.SetUIItemValue("gridInjectedPla", energyString(0f)),
        Action.SetUIItemValue("gridInjectedPic", energyString(0f))
      )
    )
  }

  test("grid injection is accounted separately and by tariff") {
    val initialState =
      State(grid = State.Grid(currentTariff = Some(GridTariff.Pla)))
    val (withInitialReading, _) =
      process(initialState, gridPower(-500f), "2026-11-02T09:00:00Z")
    val (withPicTariff, _) =
      tariffChanged(withInitialReading, GridTariff.Pic, "2026-11-02T10:00:00Z")
    val (state, _) =
      process(withPicTariff, gridPower(-500f), "2026-11-02T11:00:00Z")
    val energy = state.powerManagement.energyToday

    assertEqualsDouble(energy.gridInjectedPlaWh.toDouble, 500d, 0.1d)
    assertEqualsDouble(energy.gridInjectedPicWh.toDouble, 500d, 0.1d)
    assertEqualsDouble(energy.gridInjectedWh.toDouble, 1000d, 0.1d)
    assertEquals(energy.gridConsumedWh, 0f)
  }

  test(
    "daily totals reset at midnight without losing the current grid reading"
  ) {
    val initialState =
      State(grid = State.Grid(currentTariff = Some(GridTariff.Vall)))
    val (beforeMidnight, _) =
      process(initialState, gridPower(2000f), "2026-11-01T23:00:00Z")
    val (state, _) =
      process(beforeMidnight, gridPower(2000f), "2026-11-02T01:00:00Z")
    val energy = state.powerManagement.energyToday

    assertEquals(energy.day, Some("2026-11-02"))
    assertEqualsDouble(energy.gridConsumedWh.toDouble, 2000d, 0.1d)
    assertEqualsDouble(energy.gridConsumedVallWh.toDouble, 2000d, 0.1d)
  }

  test("home energy integration across midnight only counts the new day") {
    val oldTimestamp = Instant.parse("2026-11-01T23:59:00Z")
    val previousState = State(
      powerManagement = State.PowerManagement(
        energyToday = PowerEnergyToday(
          day = Some("2026-11-01"),
          homeConsumptionWh = 3000f,
          lastHomeConsumptionPower = Some(1000f),
          lastHomeConsumptionPowerUpdate = Some(oldTimestamp)
        )
      )
    )
    val (state, actions) = process(
      previousState,
      Event.Victron.HomeConsumptionPower(1000f),
      "2026-11-02T00:00:01Z"
    )

    assertEqualsDouble(
      state.powerManagement.energyToday.homeConsumptionWh.toDouble,
      1000d / 3600d,
      0.0001d
    )
    assertEquals(
      actions,
      Set[Action](
        Action.SetUIItemValue("homeEnergy", energyString(0f)),
        Action.SetUIItemValue("gridConsumed", energyString(0f)),
        Action.SetUIItemValue("gridInjected", energyString(0f)),
        Action.SetUIItemValue("gridConsumedVall", energyString(0f)),
        Action.SetUIItemValue("gridConsumedPla", energyString(0f)),
        Action.SetUIItemValue("gridConsumedPic", energyString(0f)),
        Action.SetUIItemValue("gridInjectedVall", energyString(0f)),
        Action.SetUIItemValue("gridInjectedPla", energyString(0f)),
        Action.SetUIItemValue("gridInjectedPic", energyString(0f))
      )
    )
  }
}
