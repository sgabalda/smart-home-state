package calespiga.mqtt.victron

import calespiga.ErrorManager
import calespiga.config.VictronMqttConfig
import calespiga.model.Event
import calespiga.model.Event.Victron.VictronEventData
import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream
import java.nio.charset.StandardCharsets
import munit.CatsEffectSuite
import scala.concurrent.duration.*

class VictronManagerSuite extends CatsEffectSuite {

  private val config = VictronMqttConfig(
    host = "localhost",
    port = 8883,
    portalId = "portal-123",
    gridConsumedPowerTopic = "",
    homeConsumptionPowerTopic = "",
    sunnyBoyProducedPowerTopic = "",
    batteriesTopic = "",
    acOutFrequencyTopic = "",
    gridSetpointWriteTopic =
      "W/{portalId}/settings/0/Settings/CGwacs/AcPowerSetPoint",
    gridSetpointRampStepWatts = 300f,
    gridSetpointRampStepInterval = 1.second,
    clientId = "test-client",
    keepAlive = 30,
    username = "user",
    password = "password",
    tlsCertificatePath = "certificate.crt"
  )

  private def consumer(messages: VictronMqttMessage*): VictronMqttConsumer =
    new VictronMqttConsumer {
      override def startConsumer(): Stream[IO, VictronMqttMessage] =
        Stream.emits(messages).covary[IO]
    }

  private final class StubProducer extends VictronMqttProducer {
    var publishedMessages = List.empty[(String, Vector[Byte])]

    override def publish(topic: String, payload: Vector[Byte]): IO[Unit] =
      IO {
        publishedMessages = publishedMessages :+ (topic -> payload)
      }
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
    val producer = new StubProducer
    val manager = VictronManager(
      consumer(firstMessage, secondMessage),
      producer,
      converter,
      config
    )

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
    val manager =
      VictronManager(consumer(message), new StubProducer, converter, config)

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

  test("publishes the grid setpoint to the configured Victron topic") {
    val producer = new StubProducer
    val manager = VictronManager(
      consumer(),
      producer,
      new StubConverter(Map.empty),
      config
    )

    manager.setGridSetpoint(500f).map { _ =>
      assertEquals(
        producer.publishedMessages.map(_._1),
        List("W/portal-123/settings/0/Settings/CGwacs/AcPowerSetPoint")
      )
      assertEquals(
        producer.publishedMessages.map { case (_, payload) =>
          new String(payload.toArray, StandardCharsets.UTF_8)
        },
        List("""{"value":500}""")
      )
    }
  }
}
