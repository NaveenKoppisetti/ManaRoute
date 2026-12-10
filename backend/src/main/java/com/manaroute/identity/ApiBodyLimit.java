package com.manaroute.identity;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.driver.AdminDriverController;
import com.manaroute.driver.DriverManagementController;
import com.manaroute.location.LocationCatalogController;
import com.manaroute.route.RouteCatalogController;
import com.manaroute.vehicle.AdminVehicleController;
import com.manaroute.vehicle.VehicleManagementController;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

@ControllerAdvice(assignableTypes = {IdentityController.class, DriverManagementController.class,
        VehicleManagementController.class, AdminDriverController.class, AdminVehicleController.class,
        LocationCatalogController.class, RouteCatalogController.class})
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
        boolean catalog = parameter.getContainingClass() == LocationCatalogController.class
                || parameter.getContainingClass() == RouteCatalogController.class;
        int limit = catalog ? 32768 : MAXIMUM_BYTES;
        if (message.getHeaders().getContentLength() > limit) {
            throw ApiFailure.validation();
        }
        byte[] body = message.getBody().readNBytes(limit + 1);
        if (body.length > limit) {
            throw ApiFailure.validation();
        }
        if (catalog) {
            requireUtf8(body);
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

    private static void requireUtf8(byte[] body) {
        try {
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body));
            while (text.hasRemaining()) {
                if (text.get() == 0) {
                    throw ApiFailure.validation();
                }
            }
        } catch (CharacterCodingException invalid) {
            throw ApiFailure.validation();
        }
    }
}
