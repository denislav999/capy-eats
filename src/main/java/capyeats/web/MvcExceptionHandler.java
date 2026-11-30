package capyeats.web;

import capyeats.kitchen.exception.KitchenNotFoundException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

@Slf4j
@ControllerAdvice
public class MvcExceptionHandler {

    @ExceptionHandler(value = KitchenNotFoundException.class, produces = MediaType.TEXT_HTML_VALUE)
    public ModelAndView kitchenNotFound(KitchenNotFoundException exception) {
        return errorView(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(value = ResponseStatusException.class, produces = MediaType.TEXT_HTML_VALUE)
    public ModelAndView requestError(ResponseStatusException exception, HttpServletResponse response) {
        exception.getHeaders().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
        HttpStatusCode status = exception.getStatusCode();
        if (status.is5xxServerError()) {
            log.error("Request failed with status {}", status.value(), exception);
        }
        return errorView(status, status.is4xxClientError() ? exception.getReason() : null);
    }

    private ModelAndView errorView(HttpStatusCode status, String detail) {
        HttpStatus standardStatus = HttpStatus.resolve(status.value());
        return new ModelAndView("error", status)
                .addObject("status", status.value())
                .addObject("error", standardStatus == null ? "Request error" : standardStatus.getReasonPhrase())
                .addObject("errorDetail", detail);
    }
}
