package coffee.catalog.api;

import java.util.ArrayList;
import java.util.List;

import coffee.catalog.model.CoffeeSort;
import coffee.catalog.service.CatalogConflictException;
import coffee.catalog.service.CatalogException;
import coffee.catalog.service.CoffeeSortService;
import jakarta.ejb.EJB;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

@Path("/coffee-sorts")
@Produces({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
@Consumes({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
public class CoffeeSortResource {
    private static final String NOT_FOUND = "Сорт кофе не найден.";

    @EJB
    private CoffeeSortService service;

    @GET
    public CoffeeSortList list(@QueryParam("roasterId") Long roasterId) {
        List<CoffeeSort> sorts = service.findAll();
        if (roasterId == null) {
            return new CoffeeSortList(sorts);
        }
        List<CoffeeSort> filteredSorts = new ArrayList<>();
        for (CoffeeSort sort : sorts) {
            if (roasterId.equals(sort.getRoaster().getId())) {
                filteredSorts.add(sort);
            }
        }
        return new CoffeeSortList(filteredSorts);
    }

    @GET
    @Path("/{id}")
    public Response find(@PathParam("id") Long id) {
        CoffeeSort sort = service.find(id);
        if (sort == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        return Response.ok(sort).build();
    }

    @POST
    public Response create(CoffeeSortRequest request, @Context UriInfo uriInfo) {
        CoffeeSort sort = save(request, null);
        return Response.created(uriInfo.getAbsolutePathBuilder().path(sort.getId().toString()).build())
                .entity(sort)
                .build();
    }

    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") Long id, CoffeeSortRequest request) {
        if (service.find(id) == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(NOT_FOUND)
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        return Response.ok(save(request, id)).build();
    }

    private CoffeeSort save(CoffeeSortRequest request, Long id) {
        if (request == null) {
            throw badRequest("Передайте данные сорта кофе.");
        }
        if (request.stock == null || request.stock.isBlank()) {
            throw badRequest("Укажите остаток на складе.");
        }
        int stock;
        try {
            stock = Integer.parseInt(request.stock.strip());
        } catch (NumberFormatException e) {
            throw badRequest("Укажите остаток целым числом от 0 до 2147483647.");
        }
        try {
            CoffeeSort sort = request.toCoffeeSort(id, stock);
            return service.save(sort, id == null ? null : request.requireVersion());
        } catch (CatalogConflictException e) {
            throw new WebApplicationException(Response.status(Response.Status.CONFLICT)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build());
        } catch (CatalogException e) {
            throw badRequest(e.getMessage());
        }
    }

    private BadRequestException badRequest(String message) {
        return new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                .entity(message)
                .type(MediaType.TEXT_PLAIN_TYPE)
                .build());
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") Long id) {
        try {
            service.delete(id);
        } catch (CatalogException e) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(e.getMessage())
                    .type(MediaType.TEXT_PLAIN_TYPE)
                    .build();
        }
        return Response.noContent().build();
    }
}
