package coffee.catalog.api;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

public abstract class VersionedRequest {
    public String version;

    long requireVersion() {
        if (version != null) {
            try {
                long value = Long.parseLong(version.strip());
                if (value >= 0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // Некорректная и отсутствующая версии дают одну ошибку запроса.
            }
        }
        throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                .entity("Передайте версию записи из последнего ответа сервера.")
                .type(MediaType.TEXT_PLAIN_TYPE)
                .build());
    }
}
