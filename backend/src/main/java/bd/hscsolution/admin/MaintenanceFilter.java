package bd.hscsolution.admin;
import bd.hscsolution.security.AuthPrincipal;import jakarta.servlet.*;import jakarta.servlet.http.*;import java.io.IOException;import org.springframework.stereotype.Component;import org.springframework.security.core.context.SecurityContextHolder;
@Component
public class MaintenanceFilter extends jakarta.servlet.http.HttpFilter{
 private final SystemControlService control; public MaintenanceFilter(SystemControlService c){control=c;}
 @Override protected void doFilter(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws IOException,ServletException{
  String path=req.getRequestURI(); if(!path.startsWith("/api/v1/")||path.startsWith("/api/v1/auth/")||path.startsWith("/api/v1/admin/")||path.startsWith("/api/v1/payment-detail/")||path.startsWith("/api/v1/payment-portal/")){chain.doFilter(req,res);return;}
  if(!control.maintenance().enabled()){chain.doFilter(req,res);return;}
  var a=SecurityContextHolder.getContext().getAuthentication();boolean admin=a!=null&&a.getAuthorities().stream().anyMatch(x->x.getAuthority().equals("ROLE_SUPER_ADMIN")||x.getAuthority().equals("ROLE_ADMIN"));
  if(admin){chain.doFilter(req,res);return;}
  res.setStatus(503);res.setContentType("application/json");res.getWriter().write("{\"code\":\"MAINTENANCE\",\"message\":"+new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(control.maintenance().message())+"}");
 }
}
