package calespiga.mqtt.victron

import calespiga.HealthStatusManager.HealthComponentManager
import calespiga.config.VictronMqttConfig
import calespiga.model.VictronMqttMessage
import cats.effect.Deferred
import cats.effect.IO
import cats.effect.ResourceIO
import fs2.Stream
import java.nio.charset.StandardCharsets
import net.sigusr.mqtt.api.*
import net.sigusr.mqtt.api.QualityOfService.AtMostOnce
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import scala.concurrent.duration.DurationInt

trait VictronMqttClient extends VictronMqttConsumer with VictronMqttProducer

object VictronMqttClient {

  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  def apply(
      config: VictronMqttConfig,
      topics: Set[String],
      healthCheck: HealthComponentManager
  ): ResourceIO[VictronMqttClient] =
    for {
      sessionDeferred <- Deferred[IO, Session[IO]].toResource
      _ <- (
        logger.info(s"Starting Victron MQTT session to ${config.host}") *>
          SessionProvider(config).use { session =>
            val connectionState = session.state.discrete.evalMap {
              case ConnectionState.SessionStarted =>
                logger.info("Victron MQTT Session started") *> session
                  .subscribe(
                    topics.toVector.map((_, AtMostOnce))
                  )
                  *> healthCheck.setHealthy *>
                  logger.info("Victron MQTT subscribed to topics")
              case other =>
                healthCheck.setUnhealthy(other.toString) *>
                  logger.error(
                    s"Victron MQTT connection set unhealthy: $other"
                  )
            }
            val keepAlive = Stream
              .awakeEvery[IO](30.seconds)
              .evalMap(_ =>
                session.publish(
                  s"R/${config.portalId}/keepalive",
                  Vector.empty,
                  AtMostOnce
                )
              )

            for {
              _ <- sessionDeferred.complete(session)
              _ <- connectionState
                .concurrently(keepAlive)
                .compile
                .drain
            } yield ()
          }
      ).background
    } yield new VictronMqttClient {
      override def startConsumer(): Stream[IO, VictronMqttMessage] =
        Stream
          .eval(sessionDeferred.get)
          .flatMap(_.messages)
          .map { message =>
            VictronMqttMessage(
              message.topic,
              new String(message.payload.toArray, StandardCharsets.UTF_8)
            )
          }

      override def publish(topic: String, payload: Vector[Byte]): IO[Unit] =
        sessionDeferred.get.flatMap(_.publish(topic, payload, AtMostOnce))
    }
}
