package coffee.catalog.api;

import java.io.IOException;

import jakarta.json.bind.JsonbException;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.ReaderInterceptor;
import jakarta.ws.rs.ext.ReaderInterceptorContext;

@Provider
public class JsonRequestInterceptor implements ReaderInterceptor {
    @Override
    public Object aroundReadFrom(ReaderInterceptorContext context) throws IOException {
        try {
            return context.proceed();
        } catch (ProcessingException e) {
            if (e.getCause() instanceof JsonbException) {
                throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                        .entity("Проверьте формат JSON и типы полей.")
                        .type(MediaType.TEXT_PLAIN_TYPE)
                        .build(), e);
            }
            throw e;
        }
    }
}
