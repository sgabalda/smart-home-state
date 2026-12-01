package calespiga.processor.battery

import calespiga.config.BatteryConfig
import calespiga.model.Action
import calespiga.model.Event.EventData
import calespiga.model.Event.Victron.BatteriesGlobalStatus
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant

object BatteryProcessor {

  private final case class Impl(config: BatteryConfig) extends SingleProcessor {
    override def process(
        state: State,
        eventData: EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match
      case BatteriesGlobalStatus(soc, temperature, power, voltage) =>
        (
          state
            .modify(_.battery)
            .setTo(
              State.Battery(
                soc = Some(soc),
                temperature = Some(temperature),
                power = Some(power),
                voltage = Some(voltage)
              )
            ),
          Set(
            Action.SetUIItemValue(config.socItem, soc.toString),
            Action.SetUIItemValue(config.temperatureItem, temperature.toString),
            Action.SetUIItemValue(config.powerItem, power.toString),
            Action.SetUIItemValue(config.voltageItem, voltage.toString)
          )
        )
      case _ =>
        (state, Set.empty)
  }

  def apply(config: BatteryConfig): SingleProcessor = Impl(config)
}
