package com.manaroute.identity;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.AdminDriverController;
import com.manaroute.driver.DriverManagementController;
import com.manaroute.vehicle.AdminVehicleController;
import com.manaroute.vehicle.VehicleManagementController;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

@ControllerAdvice(assignableTypes = {IdentityController.class, DriverManagementController.class,
        VehicleManagementController.class, AdminDriverController.class, AdminVehicleController.class})
class ApiBodyLimit extends RequestBodyAdviceAdapter {

    private static final int MAXIMUM_BYTES = 8192;

    @Override
    public boolean supports(MethodParameter parameter, Type type,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage message, MethodParameter parameter,
                                           Type type, Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        if (message.getHeaders().getContentLength() > MAXIMUM_BYTES) {
            throw ApiFailure.validation();
        }
        byte[] body = message.getBody().readNBytes(MAXIMUM_BYTES + 1);
        if (body.length > MAXIMUM_BYTES) {
            throw ApiFailure.validation();
        }
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public HttpHeaders getHeaders() {
                return message.getHeaders();
            }
        };
    }
}
