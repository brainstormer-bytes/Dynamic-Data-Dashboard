package com.axlero.dashboard.Criteria_API.security.handler;

import com.axlero.dashboard.Criteria_API.security.SecurityErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 403: the caller IS authenticated but lacks the required authority/role. */
@Component
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        SecurityErrorWriter.write(request, response, HttpStatus.FORBIDDEN,
                "You do not have permission to access this resource");
    }
}
