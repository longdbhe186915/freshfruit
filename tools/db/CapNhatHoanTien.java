import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/** Migration thu cong, khong seed/job, khong in cau hinh ket noi. */
class CapNhatHoanTien {
 @Configuration(proxyBeanMethods=false) @ImportAutoConfiguration(DataSourceAutoConfiguration.class) static class KetNoi {}
 public static void main(String[] args)throws Exception {
  System.setProperty("spring.devtools.restart.enabled","false");
  if(args.length!=3 || !args[0].equals("--apply"))throw new IllegalArgumentException("--apply database backup-directory");
  try(var ctx=new SpringApplicationBuilder(KetNoi.class).web(WebApplicationType.NONE).run("--spring.main.banner-mode=off","--logging.level.root=ERROR");var c=ctx.getBean(DataSource.class).getConnection()) {
   if(!args[1].equals(c.getCatalog()))throw new IllegalStateException("Sai database");
   Path out=Path.of(args[2]).toAbsolutePath().normalize();
   if(out.startsWith(Path.of("").toAbsolutePath().normalize()))throw new IllegalArgumentException("Backup ngoai repo");
   Files.createDirectories(out.getParent());Files.createDirectory(out);
   var backup=new LinkedHashMap<String,Object>();
   for(String table:List.of("orders","shipments","complaints","stock_documents","stock_document_lines")) {
    var data=new ArrayList<Map<String,Object>>();
    try(var s=c.createStatement();var r=s.executeQuery("SELECT * FROM "+table+" ORDER BY id")) {
     while(r.next()) {var row=new LinkedHashMap<String,Object>();for(int i=1;i<=r.getMetaData().getColumnCount();i++){var v=r.getObject(i);row.put(r.getMetaData().getColumnLabel(i),v instanceof java.util.Date?v.toString():v);} data.add(row);}
    }
    backup.put(table,data);
   }
   Files.writeString(out.resolve("before.json"),new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(backup),StandardOpenOption.CREATE_NEW);
   for(String sql:Files.readString(Path.of("tools/db/20261215-manual-refunds.sql")).split(";"))if(!sql.isBlank())try(var s=c.createStatement()){s.execute(sql);}
   System.out.println("MIGRATION OK database="+c.getCatalog()+" backup="+out);
  } catch(SQLException e){throw new IllegalStateException("SQL state="+e.getSQLState()+" code="+e.getErrorCode());}
 }
}
