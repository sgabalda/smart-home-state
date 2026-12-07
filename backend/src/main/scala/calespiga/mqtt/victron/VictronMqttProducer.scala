package calespiga.mqtt.victron

import cats.effect.IO

trait VictronMqttProducer {
  def publish(topic: String, payload: Vector[Byte]): IO[Unit]
}
