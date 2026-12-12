package coffee.catalog.api;

import static java.nio.charset.StandardCharsets.UTF_8;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.WriterInterceptor;
import jakarta.ws.rs.ext.WriterInterceptorContext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

@Provider
public class XmlStylesheetInterceptor implements WriterInterceptor {
    private static final String STYLESHEET =
            "<?xml-stylesheet type=\"text/xsl\" href=\"/coffee-catalog-rest/catalog.xsl\"?>\n";

    @Override
    public void aroundWriteTo(WriterInterceptorContext context) throws IOException {
        if (!MediaType.APPLICATION_XML_TYPE.isCompatible(context.getMediaType())) {
            context.proceed();
            return;
        }

        OutputStream response = context.getOutputStream();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        context.setOutputStream(buffer);
        try {
            context.proceed();
        } finally {
            context.setOutputStream(response);
        }

        if (buffer.size() == 0) {
            return;
        }

        String xml = buffer.toString(UTF_8);
        int start = xml.startsWith("<?xml ") ? xml.indexOf("?>") + 2 : 0;
        context.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        if (start > 0) {
            response.write((xml.substring(0, start) + "\n").getBytes(UTF_8));
        }
        response.write((STYLESHEET + xml.substring(start)).getBytes(UTF_8));
    }
}
