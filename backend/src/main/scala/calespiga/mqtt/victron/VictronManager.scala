package calespiga.mqtt.victron

import calespiga.ErrorManager
import calespiga.config.VictronMqttConfig
import calespiga.model.Event.Victron.VictronEventData
import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream
import java.nio.charset.StandardCharsets

trait VictronManager {
  def inputEventsStream
      : Stream[IO, Either[ErrorManager.Error, VictronEventData]]
  def setGridSetpoint(value: Float): IO[Unit]
}

object VictronManager {

  private final case class Impl(
      producer: VictronMqttProducer,
      consumer: VictronMqttConsumer,
      converter: VictronMessagesConverter,
      gridSetpointTopic: String
  ) extends VictronManager {
    override def inputEventsStream
        : Stream[IO, Either[ErrorManager.Error, VictronEventData]] =
      convertMessages(
        consumer.startConsumer(),
        converter
      )

    override def setGridSetpoint(value: Float): IO[Unit] =
      if (!value.isFinite)
        IO.raiseError(
          new IllegalArgumentException("Grid setpoint must be a finite number")
        )
      else {
        val payload =
          s"""{"value":${BigDecimal
              .decimal(value)
              .bigDecimal
              .stripTrailingZeros
              .toPlainString}}"""
            .getBytes(StandardCharsets.UTF_8)
            .toVector
        producer.publish(gridSetpointTopic, payload)
      }
  }

  private def convertMessages(
      messages: Stream[IO, VictronMqttMessage],
      converter: VictronMessagesConverter
  ): Stream[IO, Either[ErrorManager.Error, VictronEventData]] =
    messages.map { message =>
      converter
        .convert(message)
        .left
        .map(error => ErrorManager.Error.MqttInputError(error, message.topic))
    }

  def apply(
      consumer: VictronMqttConsumer,
      producer: VictronMqttProducer,
      converter: VictronMessagesConverter,
      config: VictronMqttConfig
  ): VictronManager = {
    Impl(
      producer,
      consumer,
      converter,
      config.gridSetpointWriteTopic.replace("{portalId}", config.portalId)
    )
  }
}
