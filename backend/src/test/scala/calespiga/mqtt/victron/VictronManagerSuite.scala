package calespiga.mqtt.victron

import calespiga.config.VictronMqttConfig
import calespiga.model.Event
import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream
import munit.CatsEffectSuite

class VictronManagerSuite extends CatsEffectSuite {

  private val config = VictronMqttConfig(
    host = "localhost",
    port = 8883,
    portalId = "portal-123",
    gridConsumedPowerTopic = "N/{portalId}/system/0/Ac/Grid/L1/Power",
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

  test(
    "decodes grid power messages and exposes configured subscription topic"
  ) {
    val message = VictronMqttMessage(
      "N/portal-123/system/0/Ac/Grid/L1/Power",
      """{"value":523}"""
    )
    val converter = VictronMessagesConverter(config)
    val manager = VictronManager(consumer(message), converter)

    for {
      result <- manager.inputEventsStream.compile.last
    } yield {
      assertEquals(converter.topics, Set(message.topic))
      assertEquals(
        result,
        Some(Right(Event.Victron.GridPowerReported(523f)))
      )
    }
  }

  test("reports malformed Victron JSON as an input error") {
    val message = VictronMqttMessage(
      "N/portal-123/system/0/Ac/Grid/L1/Power",
      """{"value":"invalid"}"""
    )
    val manager =
      VictronManager(consumer(message), VictronMessagesConverter(config))
    manager.inputEventsStream.compile.last.map {
      case Some(
            Left(
              calespiga.ErrorManager.Error.MqttInputError(error, topic)
            )
          ) =>
        assertEquals(topic, message.topic)
        assert(error.getMessage.nonEmpty)
      case other =>
        fail(s"Expected a Victron input error, got $other")
    }
  }

  test("reports messages from topics without a decoder") {
    val message =
      VictronMqttMessage("N/portal-123/unhandled", """{"value":523}""")
    val manager =
      VictronManager(consumer(message), VictronMessagesConverter(config))
    manager.inputEventsStream.compile.last.map {
      case Some(
            Left(
              calespiga.ErrorManager.Error.MqttInputError(error, topic)
            )
          ) =>
        assertEquals(topic, message.topic)
        assert(error.getMessage.contains("not found in converters"))
      case other =>
        fail(s"Expected an unknown-topic error, got $other")
    }
  }
}
