package bd.hscsolution.admin;
import jakarta.servlet.*;import jakarta.servlet.http.*;import java.io.IOException;import org.springframework.stereotype.Component;
@Component
public class SystemMetricsFilter extends jakarta.servlet.http.HttpFilter{
 private final SystemControlService service; public SystemMetricsFilter(SystemControlService s){service=s;}
 @Override protected void doFilter(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws IOException,ServletException{long t=System.nanoTime();service.begin();try{chain.doFilter(req,res);}finally{service.end((System.nanoTime()-t)/1_000_000L,res.getStatus());}}
}
