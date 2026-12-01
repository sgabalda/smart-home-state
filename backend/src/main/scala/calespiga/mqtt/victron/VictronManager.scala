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
      events: Stream[IO, Either[ErrorManager.Error, VictronEventData]]
  ) extends VictronManager {
    override def inputEventsStream
        : Stream[IO, Either[ErrorManager.Error, VictronEventData]] = events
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
      converter: VictronMessagesConverter
  ): VictronManager = {
    val events = convertMessages(
      consumer.startConsumer(),
      converter
    )
    Impl(events)
  }
}
