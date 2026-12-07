package calespiga.mqtt.victron

import calespiga.config.VictronMqttConfig
import calespiga.model.Event
import calespiga.model.Event.Victron.VictronEventData
import calespiga.model.VictronMqttMessage
import io.circe.generic.auto.*
import io.circe.parser.decode

trait VictronMessagesConverter {
  def topics: Set[String]
  def convert(message: VictronMqttMessage): Either[Throwable, VictronEventData]
}

object VictronMessagesConverter {

  private case class ValuePayload(value: Float)
  private case class BatteryPayload(
      soc: Float,
      temperature: Float,
      power: Float,
      voltage: Float
  )
  private case class BatteriesPayload(value: List[BatteryPayload])

  private def valueDecoder(
      event: Float => VictronEventData
  ): String => Either[Throwable, VictronEventData] =
    rawJson =>
      decode[ValuePayload](rawJson).map(payload => event(payload.value))

  private final case class Impl(
      topicDecoders: Map[String, String => Either[Throwable, VictronEventData]]
  ) extends VictronMessagesConverter {
    override def topics: Set[String] = topicDecoders.keySet

    override def convert(
        message: VictronMqttMessage
    ): Either[Throwable, VictronEventData] =
      topicDecoders
        .get(message.topic)
        .toRight(
          new IllegalArgumentException(
            s"Victron topic ${message.topic} not found in converters"
          )
        )
        .flatMap(_(message.rawJson))
  }

  def apply(config: VictronMqttConfig): VictronMessagesConverter = {
    val gridPowerTopic =
      config.gridConsumedPowerTopic.replace("{portalId}", config.portalId)
    val homeConsumptionPowerTopic =
      config.homeConsumptionPowerTopic.replace("{portalId}", config.portalId)
    val sunnyBoyProducedPowerTopic =
      config.sunnyBoyProducedPowerTopic.replace("{portalId}", config.portalId)
    val batteriesTopic =
      config.batteriesTopic.replace("{portalId}", config.portalId)
    val acOutFrequencyTopic =
      config.acOutFrequencyTopic.replace("{portalId}", config.portalId)
    val gridSetpointTopic =
      config.gridSetpointWriteTopic
        .replace("{portalId}", config.portalId)
        .replaceFirst("^W", "N")
    Impl(
      Map(
        gridPowerTopic -> valueDecoder(
          Event.Victron.GridPowerReported.apply
        ),
        gridSetpointTopic -> valueDecoder(
          Event.Victron.GridSetpointReported.apply
        ),
        homeConsumptionPowerTopic -> valueDecoder(
          Event.Victron.HomeConsumptionPower.apply
        ),
        sunnyBoyProducedPowerTopic -> valueDecoder(
          Event.Victron.SunnyBoyProducedPower.apply
        ),
        acOutFrequencyTopic -> valueDecoder(
          Event.Victron.ACOutFrequencyReported.apply
        ),
        batteriesTopic -> ((rawJson: String) =>
          decode[BatteriesPayload](rawJson)
            .flatMap(payload =>
              payload.value.headOption.toRight(
                new IllegalArgumentException(
                  "Victron batteries payload contains no battery"
                )
              )
            )
            .map(battery =>
              Event.Victron.BatteriesGlobalStatus(
                soc = battery.soc,
                temperature = battery.temperature,
                power = battery.power,
                voltage = battery.voltage
              ): VictronEventData
            )
        )
      )
    )
  }
}
