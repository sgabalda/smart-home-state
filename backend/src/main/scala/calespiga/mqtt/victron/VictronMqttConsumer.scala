package calespiga.mqtt.victron

import calespiga.model.VictronMqttMessage
import cats.effect.IO
import fs2.Stream

trait VictronMqttConsumer {
  def startConsumer(): Stream[IO, VictronMqttMessage]
}
