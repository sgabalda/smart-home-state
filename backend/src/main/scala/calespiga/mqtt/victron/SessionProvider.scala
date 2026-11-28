package calespiga.mqtt.victron

import calespiga.config.VictronMqttConfig
import cats.effect.IO
import cats.effect.Resource
import cats.effect.ResourceIO
import com.comcast.ip4s.Host
import com.comcast.ip4s.Port
import java.io.ByteArrayInputStream
import java.net.Socket
import java.nio.file.Files
import java.nio.file.Paths
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager
import net.sigusr.mqtt.api.*
import net.sigusr.mqtt.api.RetryConfig.Custom
import retry.RetryPolicies
import scala.concurrent.duration.DurationInt
import scala.concurrent.duration.FiniteDuration
import scala.concurrent.duration.SECONDS

object SessionProvider {

  def apply(config: VictronMqttConfig): ResourceIO[Session[IO]] = {
    val retryConfig: Custom[IO] = Custom[IO](
      RetryPolicies
        .exponentialBackoff[IO](100.milliseconds)
        .join(RetryPolicies.fullJitter[IO](FiniteDuration(2, SECONDS)))
    )
    val transportConfig =
      TransportConfig[IO](
        Host.fromString(config.host).get,
        Port.fromInt(config.port).get,
        tlsConfig = Some(TLSConfig(TLSContextKind.System)),
        retryConfig = retryConfig
      )
    val sessionConfig =
      SessionConfig(
        config.clientId,
        cleanSession = true,
        keepAlive = config.keepAlive,
        user = Some(config.username),
        password = Some(config.password)
      )

    for {
      _ <- Resource.eval(trustCertificate(config.tlsCertificatePath))
      session <- Session[IO](transportConfig, sessionConfig)
    } yield session
  }

  private def trustCertificate(certificatePath: String): IO[Unit] =
    IO.blocking {
      val certificateBytes = Files.readAllBytes(Paths.get(certificatePath))
      val parsedCertificate =
        CertificateFactory
          .getInstance("X.509")
          .generateCertificate(new ByteArrayInputStream(certificateBytes))
      val certificate = parsedCertificate match
        case x509Certificate: X509Certificate => x509Certificate
        case _                                =>
          throw new CertificateException("Configured certificate is not X.509")
      certificate.checkValidity()
      val trustManagerFactory =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm)
      trustManagerFactory.init(null: KeyStore)
      val systemTrustManager = trustManagerFactory.getTrustManagers
        .collectFirst { case trustManager: X509TrustManager =>
          trustManager
        }
        .getOrElse(
          throw new IllegalStateException(
            "No system X.509 trust manager available"
          )
        )

      val sslContext = SSLContext.getInstance("TLS")
      sslContext.init(
        null,
        Array[TrustManager](
          new VictronCertificateTrustManager(systemTrustManager, certificate)
        ),
        null
      )
      SSLContext.setDefault(sslContext)
    }

  private final class VictronCertificateTrustManager(
      systemTrustManager: X509TrustManager,
      victronCertificate: X509Certificate
  ) extends X509ExtendedTrustManager {

    override def checkClientTrusted(
        chain: Array[X509Certificate],
        authType: String
    ): Unit =
      systemTrustManager.checkClientTrusted(chain, authType)

    override def checkServerTrusted(
        chain: Array[X509Certificate],
        authType: String
    ): Unit =
      trustPinnedOrUseSystem(chain)(
        systemTrustManager.checkServerTrusted(chain, authType)
      )

    override def checkClientTrusted(
        chain: Array[X509Certificate],
        authType: String,
        socket: Socket
    ): Unit =
      systemTrustManager match
        case extended: X509ExtendedTrustManager =>
          extended.checkClientTrusted(chain, authType, socket)
        case _ => systemTrustManager.checkClientTrusted(chain, authType)

    override def checkServerTrusted(
        chain: Array[X509Certificate],
        authType: String,
        socket: Socket
    ): Unit =
      trustPinnedOrUseSystem(chain) {
        systemTrustManager match
          case extended: X509ExtendedTrustManager =>
            extended.checkServerTrusted(chain, authType, socket)
          case _ => systemTrustManager.checkServerTrusted(chain, authType)
      }

    override def checkClientTrusted(
        chain: Array[X509Certificate],
        authType: String,
        engine: SSLEngine
    ): Unit =
      systemTrustManager match
        case extended: X509ExtendedTrustManager =>
          extended.checkClientTrusted(chain, authType, engine)
        case _ => systemTrustManager.checkClientTrusted(chain, authType)

    override def checkServerTrusted(
        chain: Array[X509Certificate],
        authType: String,
        engine: SSLEngine
    ): Unit =
      trustPinnedOrUseSystem(chain) {
        systemTrustManager match
          case extended: X509ExtendedTrustManager =>
            extended.checkServerTrusted(chain, authType, engine)
          case _ => systemTrustManager.checkServerTrusted(chain, authType)
      }

    override def getAcceptedIssuers: Array[X509Certificate] =
      systemTrustManager.getAcceptedIssuers :+ victronCertificate

    private def trustPinnedOrUseSystem(
        chain: Array[X509Certificate]
    )(systemValidation: => Unit): Unit =
      try systemValidation
      catch {
        case _: CertificateException =>
          if (chain != null && chain.headOption.contains(victronCertificate))
            victronCertificate.checkValidity()
          else
            throw new CertificateException(
              "Server certificate is not trusted by the system or configured Victron certificate"
            )
      }
  }

}
