package calespiga.shared

import io.circe.Decoder
import io.circe.Encoder
import sttp.tapir.Schema

enum FanMode(val command: String) {
  case Off extends FanMode("off")
  case On extends FanMode("on")
  case Automatic extends FanMode("automatic")
}

object FanMode {
  def fromCommand(command: String): Either[String, FanMode] =
    command.toLowerCase match {
      case "off"       => Right(FanMode.Off)
      case "on"        => Right(FanMode.On)
      case "automatic" => Right(FanMode.Automatic)
      case other       => Left(s"Invalid fan mode: $other")
    }

  given Encoder[FanMode] =
    Encoder.encodeString.contramap(_.command)

  given Decoder[FanMode] =
    Decoder.decodeString.emap(fromCommand)

  given Schema[FanMode] =
    Schema.schemaForString.map(fromCommand(_).toOption)(_.command)
}

final case class BatteriesClosetSettings(
    revision: ApiRevision,
    goalBatteriesClosetTemperature: Double,
    fanMode: FanMode
)
