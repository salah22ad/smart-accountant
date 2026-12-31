package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.zip.*;

public class PriceWorkbookTest {
    private InputStream sample(String headers,String price,String second)throws Exception{
        var bytes=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(bytes)){
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            String xml="<worksheet><sheetData>";
            int n=0;
            for(String line:new String[]{headers,"A,0012,"+price,second+",0012,15"}){
                xml+="<row r='"+(++n)+"'>";
                int c=0;
                for(String v:line.split(","))xml+="<c r='"+(char)('A'+c++)+n+"' t='inlineStr'><is><t>"+v+"</t></is></c>";
                xml+="</row>";
            }
            zip.write((xml+"</sheetData></worksheet>").getBytes("UTF-8"));
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
    @Test public void readsBothLanguages()throws Exception{
        for(String headers:new String[]{"القائمة,الباركود,السعر","List,Barcode,Price"}){
            var rows=PriceWorkbook.read(sample(headers,"12.25","B"));
            assertEquals(2,rows.size());
            assertEquals("0012",rows.get(0).barcode);
            assertEquals(1225,rows.get(0).cents);
        }
    }
    @Test(expected=IllegalArgumentException.class) public void duplicates()throws Exception{
        PriceWorkbook.read(sample("List,Barcode,Price","1","A"));
    }
    @Test(expected=IllegalArgumentException.class) public void zero()throws Exception{
        PriceWorkbook.read(sample("List,Barcode,Price","0","B"));
    }
}
