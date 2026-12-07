package calespiga.mqtt.victron

import calespiga.ErrorManager
import calespiga.model.Event.Victron.VictronEventData
import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream

trait VictronManager {
  def inputEventsStream
      : Stream[IO, Either[ErrorManager.Error, VictronEventData]]
}

object VictronManager {

  private final case class Impl(
      producer: VictronMqttProducer,
      consumer: VictronMqttConsumer,
      converter: VictronMessagesConverter
  ) extends VictronManager {
    override def inputEventsStream
        : Stream[IO, Either[ErrorManager.Error, VictronEventData]] =
      convertMessages(
        consumer.startConsumer(),
        converter
      )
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
      converter: VictronMessagesConverter
  ): VictronManager = {
    Impl(producer, consumer, converter)
  }
}
