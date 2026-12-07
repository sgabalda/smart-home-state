package calespiga.processor.power

import calespiga.config.PowerProcessorConfig
import calespiga.mqtt.victron.VictronManager
import calespiga.processor.EffectfulProcessor
import calespiga.processor.power.dynamic.DynamicConsumerOrderer
import calespiga.processor.power.dynamic.DynamicPowerConsumer
import calespiga.processor.power.dynamic.DynamicPowerPriorityProcessor
import java.time.ZoneId

object PowerProcessor {

  def apply(
      config: PowerProcessorConfig,
      zoneId: ZoneId,
      dynamicConsumers: Set[DynamicPowerConsumer],
      victronManager: VictronManager
  ): EffectfulProcessor =
    ACOutFrequencyProcessor(config.acOutFrequencyItem).toEffectful
      .andThen(GridSetpointProcessor(config.gridSetpointItem).toEffectful)
      .andThen(
        PowerAvailableProcessor(config.powerAvailable, zoneId).toEffectful
      )
      .andThen(
        PowerEnergyTodayProcessor(config.energyToday, zoneId).toEffectful
          .andThen(
            DynamicPowerProcessor(
              DynamicConsumerOrderer(),
              dynamicConsumers,
              config.dynamicPower,
              config.powerAvailable.acOutFrequencyMaxAge,
              victronManager
            ).andThen(DynamicPowerPriorityProcessor().toEffectful)
          )
      )
}
