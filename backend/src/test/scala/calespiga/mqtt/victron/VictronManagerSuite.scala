package calespiga.mqtt.victron

import calespiga.ErrorManager
import calespiga.model.Event
import calespiga.model.Event.Victron.VictronEventData
import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream
import munit.CatsEffectSuite

class VictronManagerSuite extends CatsEffectSuite {

  private def consumer(messages: VictronMqttMessage*): VictronMqttConsumer =
    new VictronMqttConsumer {
      override def startConsumer(): Stream[IO, VictronMqttMessage] =
        Stream.emits(messages).covary[IO]
    }

  private val producer: VictronMqttProducer = new VictronMqttProducer {
    override def publish(topic: String, payload: Vector[Byte]): IO[Unit] =
      IO.unit
  }

  private final class StubConverter(
      results: Map[String, Either[Throwable, VictronEventData]]
  ) extends VictronMessagesConverter {
    var convertedMessages = List.empty[VictronMqttMessage]

    override def topics: Set[String] = results.keySet

    override def convert(
        message: VictronMqttMessage
    ): Either[Throwable, VictronEventData] = {
      convertedMessages = convertedMessages :+ message
      results.getOrElse(
        message.topic,
        Left(
          new IllegalArgumentException(
            s"Victron topic ${message.topic} not found in converters"
          )
        )
      )
    }
  }

  test("uses the converter for each message and emits converted events") {
    val firstMessage = VictronMqttMessage("N/portal-123/topic/one", "payload")
    val secondMessage = VictronMqttMessage("N/portal-123/topic/two", "payload")
    val firstEvent = Event.Victron.GridPowerReported(523f)
    val secondEvent =
      Event.Victron.BatteriesGlobalStatus(79f, 17f, -302f, 53.05f)
    val converter = new StubConverter(
      Map(
        firstMessage.topic -> Right(firstEvent),
        secondMessage.topic -> Right(secondEvent)
      )
    )
    val manager =
      VictronManager(consumer(firstMessage, secondMessage), producer, converter)

    manager.inputEventsStream.compile.toList.map { events =>
      assertEquals(
        converter.convertedMessages,
        List(firstMessage, secondMessage)
      )
      assertEquals(
        events,
        List(Right(firstEvent), Right(secondEvent))
      )
    }
  }

  test("wraps converter errors with the message topic") {
    val message = VictronMqttMessage("N/portal-123/unhandled", "payload")
    val converter = new StubConverter(Map.empty)
    val manager = VictronManager(consumer(message), producer, converter)

    manager.inputEventsStream.compile.last.map {
      case Some(
            Left(
              ErrorManager.Error.MqttInputError(error, topic)
            )
          ) =>
        assertEquals(converter.convertedMessages, List(message))
        assertEquals(topic, message.topic)
        assert(error.getMessage.contains("not found in converters"))
      case other =>
        fail(s"Expected a Victron input error, got $other")
    }
  }
}
