package com.hpp.accountantpro.utils;

import java.io.*;
import java.util.zip.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class BankWorkbookTest {
    private byte[] file(String headers,String date,String amount,String mode)throws Exception{
        var data=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(data)){
            zip.putNextEntry(new ZipEntry("xl/workbook.xml"));
            zip.write(("<workbook><workbookPr date1904='"+mode+"'/></workbook>").getBytes("UTF-8"));
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            String[] names=headers.split(",");
            String xml="<worksheet><sheetData><row r='1'>";
            for(int i=0;i<3;i++)xml+="<c r='"+(char)('A'+i)+"1' t='inlineStr'><is><t>"+names[i]+"</t></is></c>";
            xml+="</row><row r='2'><c r='A2'><v>"+date+"</v></c><c r='B2'>"+amount+"</c>"+
                    "<c r='C2' t='inlineStr'><is><t>0012</t></is></c></row></sheetData></worksheet>";
            zip.write(xml.getBytes("UTF-8"));
        }
        return data.toByteArray();
    }
    @Test public void supportsBothLanguages()throws Exception{
        for(String title:new String[]{"date,amount,reference","التاريخ,المبلغ,المرجع"}){
            var line=BankComparison.readFile(file(title,"46023","<v>-1.25</v>","0")).get(0);
            assertEquals("2026-01-01",line.date.toString());
            assertEquals(-125,line.cents);
            assertEquals("0012",line.reference);
        }
    }
    @Test(expected=IllegalArgumentException.class) public void noFormula()throws Exception{
        BankComparison.readFile(file("date,amount,reference","46023","<f>1+1</f><v>2</v>","0"));
    }
    @Test(expected=IOException.class) public void noUnrecognisedCalendar()throws Exception{
        BankComparison.readFile(file("date,amount,reference","46023","<v>2</v>","1"));
    }
}
