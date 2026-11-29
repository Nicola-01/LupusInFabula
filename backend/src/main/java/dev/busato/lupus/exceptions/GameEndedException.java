package dev.busato.lupus.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** 409: the game has a winner, no more steps can be played. */
public class GameEndedException extends ErrorResponseException {
  public GameEndedException() {
    super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The game is over"), null);
  }
}
