package calespiga.mqtt.victron

import calespiga.HealthStatusManager.HealthComponentManager
import calespiga.config.VictronMqttConfig
import calespiga.model.Event.EventData
import cats.effect.Deferred
import cats.effect.IO
import cats.effect.Resource
import cats.effect.ResourceIO
import fs2.Stream
import java.nio.charset.StandardCharsets
import net.sigusr.mqtt.api.*
import net.sigusr.mqtt.api.QualityOfService.AtMostOnce
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import scala.concurrent.duration.DurationInt

trait VictronMqttConsumer {
  def startConsumer(): Stream[IO, EventData]
}

object VictronMqttConsumer {

  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  private final case class Impl(messages: Stream[IO, EventData])
      extends VictronMqttConsumer {
    override def startConsumer(): Stream[IO, EventData] = messages
  }

  private val Disabled: VictronMqttConsumer = Impl(Stream.empty)

  private[mqtt] def subscriptionTopics(
      portalId: String,
      topics: String
  ): Vector[String] =
    topics
      .split(",")
      .iterator
      .map(_.trim)
      .filter(_.nonEmpty)
      .map(_.replace("{portalId}", portalId))
      .toVector

  def apply(
      config: VictronMqttConfig,
      healthCheck: HealthComponentManager
  ): ResourceIO[VictronMqttConsumer] =
    if (!config.enabled)
      Resource
        .eval(healthCheck.setHealthy)
        .flatMap(_ => Resource.pure(Disabled))
    else
      for {
        sessionDeferred <- Deferred[IO, Session[IO]].toResource
        _ <- (
          logger.info(s"Starting Victron MQTT session to ${config.host}") *>
            SessionProvider(config).use { session =>
              val connectionState = session.state.discrete.evalMap {
                case ConnectionState.SessionStarted =>
                  logger.info("Victron MQTT Session started") *> session
                    .subscribe(
                      subscriptionTopics(config.portalId, config.topics)
                        .map((_, AtMostOnce))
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
      } yield Impl(
        Stream
          .eval(sessionDeferred.get)
          .flatMap(_.messages)
          .evalTap { message =>
            val payload =
              new String(message.payload.toArray, StandardCharsets.UTF_8)
            logger.info(s"Victron MQTT [${message.topic}] $payload")
          }
          .drain
      )
}
