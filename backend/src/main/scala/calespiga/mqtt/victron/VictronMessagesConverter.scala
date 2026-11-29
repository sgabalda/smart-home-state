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
    Impl(
      Map(
        gridPowerTopic -> ((rawJson: String) =>
          decode[ValuePayload](rawJson)
            .map(payload =>
              Event.Victron.GridPowerReported(payload.value): VictronEventData
            )
        )
      )
    )
  }
}
