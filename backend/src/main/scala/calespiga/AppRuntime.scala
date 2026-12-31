package calespiga

import calespiga.model.Action
import calespiga.model.State
import calespiga.model.StateRevision
import cats.effect.IO
import cats.effect.kernel.Outcome
import com.softwaremill.quicklens.*
import fs2.Stream
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

object AppRuntime {
  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  def run(resources: AppResources): IO[Unit] = {
    logger.info("Starting application runtime") *>
      Stream
        .eval(resources.statePersistence.loadState.flatMap {
          case Left(value) =>
            resources.errorManager.manageError(value) *>
              StateRevision.default.flatMap(fallbackStateRev =>
                resources.consolidatedState
                  .set(Some(fallbackStateRev))
                  .as(fallbackStateRev)
              )

          case Right(value) =>
            StateRevision
              .initial(value)
              .flatMap(stateRev => {
                resources.consolidatedState.set(Some(stateRev)).as(stateRev)
              })
        })
        .flatMap { initialState =>
          resources.inputStream
            .evalMapAccumulate(initialState) { case (current, event) =>
              event.revisionMetadata match {
                case None =>
                  resources.processor.process(current.state, event).map {
                    case (nextState, actions) =>
                      (current.modify(_.state).setTo(nextState), actions)
                  }
                case Some(revMetadata) =>
                  logger.info(
                    "Received a revision event, cheking if revisions match"
                  ) *> (revMetadata.checkWithRevision(current.revision) match {
                    case None =>
                      // the check failed, can not apply the event
                      logger.info(
                        "Revision checking failed, not applying event"
                      ) *>
                        revMetadata.signalConfirmation
                          .complete(false)
                          .as((current, Set.empty[Action]))
                    case Some(nextRev) =>
                      // the check succeeded, update the revision and apply the event
                      logger.info(
                        "Revision checking succeeded, applying event and updating revision"
                      ) *>
                        resources.processor.process(current.state, event).map {
                          case (nextState, actions) =>
                            (
                              current
                                .modify(_.state)
                                .setTo(nextState)
                                .modify(_.revision)
                                .setTo(nextRev),
                              actions
                            )
                        } <* revMetadata.signalConfirmation.complete(true)
                  })
              }

            }
            .evalMap { (stateRev, actions) =>
              resources.consolidatedState.set(Some(stateRev)) *>
                resources.statePersistence
                  .saveState(stateRev.state) *> resources.executor
                  .execute(actions)
                  .flatMap { errors =>
                    resources.errorManager.manageErrors(errors)
                  }
            }
        }
        .compile
        .drain
        .guaranteeCase {
          case Outcome.Succeeded(_) =>
            logger.info("Application runtime shut down cleanly")
          case Outcome.Canceled() =>
            logger.warn("Application runtime was cancelled during shutdown")
          case Outcome.Errored(reason) =>
            logger.error(reason)("Application runtime shut down with an error")
        }
  }
}
