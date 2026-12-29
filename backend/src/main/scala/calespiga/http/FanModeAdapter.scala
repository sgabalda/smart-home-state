package calespiga.http

import calespiga.model.FanSignal
import calespiga.shared.FanMode

private[http] object FanModeAdapter {
  def fanMode(command: FanSignal.UserCommand): FanMode = command match {
    case FanSignal.TurnOff      => FanMode.Off
    case FanSignal.TurnOn       => FanMode.On
    case FanSignal.SetAutomatic => FanMode.Automatic
  }

  def fanModeToCommand(mode: FanMode): FanSignal.UserCommand = mode match {
    case FanMode.Off       => FanSignal.TurnOff
    case FanMode.On        => FanSignal.TurnOn
    case FanMode.Automatic => FanSignal.SetAutomatic
  }
}
