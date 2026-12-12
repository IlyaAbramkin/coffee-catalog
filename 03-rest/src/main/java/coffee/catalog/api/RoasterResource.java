package coffee.catalog.api;

import coffee.catalog.model.Roaster;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
import coffee.catalog.service.RoasterService;
import jakarta.ejb.EJB;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("/roasters")
@Produces({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
@Consumes({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
public class RoasterResource {
    private static final String NOT_FOUND = "Обжарщик не найден.";

    @EJB
    private RoasterService service;

    @GET
    public RoasterList list() {
        return new RoasterList(service.findAll());
    }

    @GET
    @Path("/{id}")
    public Response find(@PathParam("id") Long id) {
        Roaster roaster = service.find(id);
        if (roaster == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        return Response.ok(roaster).build();
    }

    @POST
    public Response create(Roaster roaster, @Context UriInfo uriInfo) {
        if (roaster == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Передайте данные обжарщика.")
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        roaster.setId(null);
        roaster.setVersion(null);
        try {
            Roaster saved = service.save(roaster);
            return Response.created(uriInfo.getAbsolutePathBuilder().path(saved.getId().toString()).build())
                    .entity(saved)
                    .build();
        } catch (CatalogException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
    }

    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") Long id, Roaster roaster) {
        if (service.find(id) == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        if (roaster == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Передайте данные обжарщика.")
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        roaster.setId(id);
        try {
            return Response.ok(service.save(roaster)).build();
        } catch (CatalogConflictException e) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        } catch (CatalogException e) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") Long id) {
        try {
            service.delete(id);
        } catch (CatalogException e) {
            if (service.find(id) == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity(NOT_FOUND)
                        .type(MediaType.TEXT_PLAIN_TYPE)
                        .build();
            }
            return Response.status(Response.Status.CONFLICT)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        return Response.noContent().build();
    }
}
