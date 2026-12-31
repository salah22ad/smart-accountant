package com.hpp.accountantpro.utils;
import static org.junit.Assert.*;
import org.junit.Test;
import java.io.*;
import java.util.zip.*;

public class AccountWorkbookTest {
    private InputStream file(String language,String... rows)throws Exception{
        return template("accounts-"+language,rows);
    }
    private InputStream template(String name,String... rows)throws Exception{
        var bytes=new ByteArrayOutputStream();
        try(var in=new ZipInputStream(new FileInputStream("src/main/assets/"+name+".xlsx"));
            var out=new ZipOutputStream(bytes)){
            for(ZipEntry entry;(entry=in.getNextEntry())!=null;){
                if(!entry.getName().equals("xl/worksheets/sheet1.xml"))continue;
                String xml=new String(in.readAllBytes(),"UTF-8");
                StringBuilder data=new StringBuilder();
                int n=1;
                for(String row:rows){
                    data.append("<row r='"+(++n)+"'>");
                    int k=0;
                    for(String v:row.split(";",-1))data.append("<c r='"+(char)('A'+k++)+n+"' t='inlineStr'><is><t>"+v+"</t></is></c>");
                    data.append("</row>");
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                out.write((xml.substring(0,xml.indexOf("</row>")+6)+data+"</sheetData></worksheet>").getBytes("UTF-8"));
                break;
            }
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
    @Test public void signedOpeningBothTemplates()throws Exception{
        for(String lang:new String[]{"ar","en"}){
            var rows=AccountWorkbook.read(file(lang,"52;52991;A;150.50;","52;52992;B;;35"));
            assertEquals(150.5,rows.get(0).opening("DEBIT"),0);
            assertEquals(-150.5,rows.get(0).opening("CREDIT"),0);
            assertEquals(35,rows.get(1).opening("CREDIT"),0);
            assertEquals(-35,rows.get(1).opening("DEBIT"),0);
        }
    }
    @Test(expected=IllegalArgumentException.class) public void duplicate()throws Exception{
        AccountWorkbook.read(file("ar","52;52991;A;;","52;52991;B;;"));
    }
    @Test(expected=IllegalArgumentException.class) public void bothSides()throws Exception{
        AccountWorkbook.read(file("en","52;52991;A;5;5"));
    }
    @Test(expected=IllegalArgumentException.class) public void protectedInventory()throws Exception{
        AccountWorkbook.read(file("ar","11;110499;A;5;"));
    }

    @Test public void productOpenings()throws Exception{
        for(String name:new String[]{"products","products-en"}){
            var rows=ProductWorkbook.read(template(name,"0001;Water;Box;2;4;;Main;1.125"));
            assertEquals("Main",rows.get(0).warehouse);
            assertEquals(1.125,rows.get(0).opening,0);
            for(String row:new String[]{"001;A;B;1;2;;;2","001;A;B;0;2;;S;2","001;A;B;1;2;;S;-3"}){
                try{ProductWorkbook.read(template(name,row));fail();}
                catch(IllegalArgumentException e){assertEquals("2",e.getMessage());}
            }
        }
    }
}
