package calespiga

import calespiga.config.MqttConfig
import calespiga.config.OpenHabConfig
import calespiga.config.StatePersistenceConfig
import calespiga.config.VictronMqttConfig
import calespiga.model.State
import calespiga.mqtt.Consumer
import calespiga.mqtt.Producer
import calespiga.mqtt.victron.VictronMqttConsumer
import calespiga.openhab.APIClient
import calespiga.persistence.StatePersistence
import cats.effect.IO
import cats.effect.Ref
import cats.effect.ResourceIO

trait ExternalInterfaces {
  def mqttConsumer(
      config: MqttConfig,
      topics: Set[String],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[Consumer]

  def mqttProducer(
      config: MqttConfig,
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[Producer]

  def victronMqttConsumer(
      config: VictronMqttConfig,
      topics: Set[String],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[VictronMqttConsumer]

  def apiClient(
      config: OpenHabConfig,
      healthRestApi: HealthStatusManager.HealthComponentManager,
      healthWebSocket: HealthStatusManager.HealthComponentManager
  ): ResourceIO[APIClient]

  def statePersistence(
      config: StatePersistenceConfig,
      errorManager: ErrorManager,
      currentStateRef: Ref[IO, Option[State]],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[StatePersistence]
}

object DefaultExternalInterfaces extends ExternalInterfaces {
  override def mqttConsumer(
      config: MqttConfig,
      topics: Set[String],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[Consumer] =
    Consumer(config, topics, healthCheck)

  override def mqttProducer(
      config: MqttConfig,
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[Producer] =
    Producer(config, healthCheck)

  override def victronMqttConsumer(
      config: VictronMqttConfig,
      topics: Set[String],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[VictronMqttConsumer] =
    VictronMqttConsumer(config, topics, healthCheck)

  override def apiClient(
      config: OpenHabConfig,
      healthRestApi: HealthStatusManager.HealthComponentManager,
      healthWebSocket: HealthStatusManager.HealthComponentManager
  ): ResourceIO[APIClient] =
    APIClient(config, healthRestApi, healthWebSocket)

  override def statePersistence(
      config: StatePersistenceConfig,
      errorManager: ErrorManager,
      currentStateRef: Ref[IO, Option[State]],
      healthCheck: HealthStatusManager.HealthComponentManager
  ): ResourceIO[StatePersistence] =
    StatePersistence(config, errorManager, currentStateRef, healthCheck)
}
