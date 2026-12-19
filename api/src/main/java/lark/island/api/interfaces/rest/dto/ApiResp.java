package lark.island.api.interfaces.rest.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

/** REST 响应体。 */
@Data
@Builder
public class ApiResp {
    private Date timestamp;
    private String error;
    private Object context;
}
