package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.zip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class ProductWorkbookTest {
    private InputStream sample(){return getClass().getResourceAsStream("/catalog123.xlsx");}
    @Test public void preservesTextCodeAndPrices() throws Exception {
        var rows=ProductWorkbook.read(sample());
        assertEquals(1,rows.size());
        assertEquals("001234",rows.get(0).barcode);
        assertEquals(10,rows.get(0).cost,0);
        assertEquals(20,rows.get(0).retail,0);
        assertEquals(15,rows.get(0).wholesale,0);
    }
    @Test public void invalidRowCannotSilentlyPass() throws Exception {
        try(var input=new ZipInputStream(sample())){
            for(ZipEntry entry;(entry=input.getNextEntry())!=null;){
                if(!entry.getName().equals("xl/worksheets/sheet1.xml"))continue;
                String xml=new String(input.readAllBytes(),StandardCharsets.UTF_8);
                for(String bad:new String[]{"-10","10.001","<x:f>5+5</x:f>10"}){
                    var bytes=new ByteArrayOutputStream();
                    try(var zip=new ZipOutputStream(bytes)){
                        zip.putNextEntry(new ZipEntry(entry.getName()));
                        zip.write(xml.replace(">10</x:v>",">"+bad+"</x:v>").getBytes(StandardCharsets.UTF_8));
                    }
                    try{ProductWorkbook.read(new ByteArrayInputStream(bytes.toByteArray()));fail();}
                    catch(IllegalArgumentException expected){assertEquals("2",expected.getMessage());}
                }
                return;
            }
            fail();
        }
    }
}
