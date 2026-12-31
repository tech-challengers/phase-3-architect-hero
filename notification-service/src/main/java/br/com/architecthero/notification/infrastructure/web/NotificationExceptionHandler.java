package br.com.architecthero.notification.infrastructure.web;

import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.notification.application.usecase.RespondNotificationUseCase;
import br.com.architecthero.notification.infrastructure.web.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Traduz erros de domínio nas respostas do contrato: {@code 404} para link inválido, {@code 409} para recusa. */
@RestControllerAdvice
public class NotificationExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationExceptionHandler.class);

    private final NotificationPageRenderer pageRenderer;

    public NotificationExceptionHandler(NotificationPageRenderer pageRenderer) {
        this.pageRenderer = pageRenderer;
    }

    @ExceptionHandler({EntityNotFoundException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> invalidLink(Exception ex, HttpServletRequest request) {
        if (isPageRequest(request)) {
            return NotificationController.html(HttpStatus.NOT_FOUND, pageRenderer.renderNotFound());
        }
        return json(HttpStatus.NOT_FOUND, new ErrorResponse("INVALID_LINK", "Link inválido."));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> refused(ConflictException ex) {
        ErrorResponse body = new ErrorResponse(ex.getCode(), ex.getMessage());
        Object contact = ex.getDetails().get(RespondNotificationUseCase.UNIT_CONTACT_EMAIL);
        if (contact != null) {
            body.setUnitContactEmail(contact.toString());
        }
        if ("CONCURRENT_MODIFICATION".equals(ex.getCode())) {
            log.warn("Respostas simultâneas não resolvidas após novas tentativas");
        }
        return json(HttpStatus.CONFLICT, body);
    }

    /** O {@code GET} do link devolve página; os {@code POST} devolvem JSON. */
    private static boolean isPageRequest(HttpServletRequest request) {
        return "GET".equals(request.getMethod());
    }

    private static ResponseEntity<ErrorResponse> json(HttpStatus status, ErrorResponse body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
