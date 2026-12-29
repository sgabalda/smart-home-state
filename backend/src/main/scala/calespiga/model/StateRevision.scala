package calespiga.model

import cats.effect._
final case class StateRevision(
    state: State,
    revision: StateRevision.Revision
)

object StateRevision {
  case class Revision(
      startupId: String,
      batteriesClosetRevision: Long
  )

  object Revision {
    def apply(startupId: String): Revision = Revision(startupId, 0)
  }

  def initial(state: State): IO[StateRevision] =
    IO.realTimeInstant.map(now => StateRevision(state, Revision(now.toString)))

  def default: IO[StateRevision] = initial(State())
}
