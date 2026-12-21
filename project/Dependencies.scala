import sbt.*

object Dependencies {
  object Versions {
    val cats_effect = "3.7.1"

    val circe = "0.14.17"

    val fs2 = "3.16.0"

    val fs2_mqtt = "1.0.1"

    val http4s = "0.23.39"

    val http4s_netty = "0.7.5"

    val janino = "3.1.12"

    val log4cats = "2.8.0"

    val logback = "1.6.10"

    val munit = "2.2.1"

    val pureconfig = "0.17.12"

    val quicklens = "1.9.15"

    val sttp = "4.2.0"

    val tapir = "1.14.3"

    val apispec = "0.12.1"
  }

  val sharedDependencies: Seq[ModuleID] = Seq(
    "io.circe" %% "circe-generic" % Versions.circe,
    "com.softwaremill.sttp.tapir" %% "tapir-core" % Versions.tapir,
    "com.softwaremill.sttp.tapir" %% "tapir-json-circe" % Versions.tapir,
    "com.softwaremill.sttp.tapir" %% "tapir-openapi-docs" % Versions.tapir,
    "com.softwaremill.sttp.apispec" %% "openapi-circe" % Versions.apispec
  )

  val backendDependencies: Seq[ModuleID] = Seq(
    "org.typelevel" %% "cats-effect" % Versions.cats_effect,
    "org.typelevel" %% "cats-effect-kernel" % Versions.cats_effect,
    "org.typelevel" %% "cats-effect-std" % Versions.cats_effect,
    "io.circe" %% "circe-core" % Versions.circe, // Core functionality
    "io.circe" %% "circe-generic" % Versions.circe, // Auto-derivation for case classes
    "io.circe" %% "circe-parser" % Versions.circe,
    "co.fs2" %% "fs2-io" % Versions.fs2,
    "co.fs2" %% "fs2-scodec" % Versions.fs2,
    "net.sigusr" %% "fs2-mqtt" % Versions.fs2_mqtt,
    "org.codehaus.janino" % "janino" % Versions.janino,
    "org.http4s" %% "http4s-netty-server" % Versions.http4s_netty,
    "org.http4s" %% "http4s-dsl" % Versions.http4s,
    "org.http4s" %% "http4s-circe" % Versions.http4s,
    "org.typelevel" %% "log4cats-core" % Versions.log4cats,
    "org.typelevel" %% "log4cats-slf4j" % Versions.log4cats,
    "ch.qos.logback" % "logback-classic" % Versions.logback,
    "com.github.pureconfig" %% "pureconfig-core" % Versions.pureconfig,
    "com.softwaremill.quicklens" %% "quicklens" % Versions.quicklens,
    "com.softwaremill.sttp.client4" %% "core" % Versions.sttp,
    "com.softwaremill.sttp.client4" %% "cats" % Versions.sttp,
    "com.softwaremill.sttp.client4" %% "fs2" % Versions.sttp,
    "com.softwaremill.sttp.tapir" %% "tapir-http4s-server" % Versions.tapir
  )

  val backendTesting: Seq[ModuleID] = Seq(
    "org.typelevel" %% "munit-cats-effect" % Versions.munit,
    "org.typelevel" %% "cats-effect-testkit" % Versions.cats_effect
  ).map(_ % Test)
}
