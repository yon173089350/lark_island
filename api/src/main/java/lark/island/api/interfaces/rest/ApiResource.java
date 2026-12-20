package lark.island.api.interfaces.rest;

import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import lark.island.api.application.ApiRequestDispatcher;
import lark.island.api.interfaces.rest.dto.ApiResp;
import lombok.extern.log4j.Log4j2;

import java.util.Date;
import java.util.Map;
import java.util.stream.Collectors;

/** REST entry point: POST /api/{reqId}, delegated to {@link ApiRequestDispatcher} in the application layer. */
@Log4j2
@Path("/api")
public class ApiResource {

    private final ApiRequestDispatcher dispatcher;

    @Inject
    public ApiResource(ApiRequestDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @Path("/{reqId}")
    @POST
    public Response reqHandle(@PathParam("reqId") String reqId, @Context HttpHeaders httpHeaders, Object req) {

        // Lambda instead of Map.Entry::getKey: the method reference triggers an ECJ null-analysis
        // warning ("parameter 'this' provided via method descriptor ... needs unchecked conversion")
        // under java.compile.nullAnalysis.mode=automatic; behaviour is identical.
        Map<String, String> reqHdr = httpHeaders.getRequestHeaders().entrySet().stream().collect(Collectors.toMap(e -> e.getKey(), e -> e.getValue().getFirst()));
        ApiResp resp = ApiResp.builder().timestamp(new Date()).build();
        Response response;
        try {
            resp.setContext(dispatcher.dispatch(reqId, reqHdr, req));
            response = Response.ok(resp).build();
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            resp.setError(ex.getMessage());
            response = Response.status(Response.Status.BAD_REQUEST).entity(resp).build();
        }

        return response;

    }
}
