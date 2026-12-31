package com.hpp.accountantpro.utils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

/** Single-sheet import format. No formulas, relationships, or external data are evaluated. */
public final class ProductWorkbook {
    private ProductWorkbook(){}
    public static final class Row {
        public final String barcode,name,unit,warehouse;
        public final double opening;
        public final double cost,retail,wholesale;
        public final int number;
        Row(String[] values,int n){
            number=n;
            barcode=values[0]; name=values[1]; unit=values[2];
            if(!barcode.matches("[A-Za-z0-9._/-]{1,64}") || name.isEmpty() || name.length()>120 ||
                    unit.isEmpty() || unit.length()>40)throw new IllegalArgumentException();
            cost=price(values[3]); retail=price(values[4]);
            warehouse=values[6];
            String qty=NumericInputHelper.toAsciiDigits(values[7]).replace('٫','.');
            if(!qty.isEmpty() && !qty.matches("[0-9]{1,9}([.][0-9]{1,3})?"))throw new IllegalArgumentException();
            opening=qty.isEmpty()?0:Double.parseDouble(qty);
            if(opening>0 && (warehouse.isEmpty() || opening*cost<0.005 || opening*cost>1e11))throw new IllegalArgumentException();
            wholesale=values[5].isEmpty()?retail:price(values[5]);
        }
        private static double price(String value){
            if(!value.matches("[0-9]{1,10}([.][0-9]{1,2})?"))throw new IllegalArgumentException();
            return Double.parseDouble(value);
        }
    }
    private static NodeList nodes(byte[] bytes,String tag)throws Exception{
        String xml=new String(bytes,StandardCharsets.UTF_8);
        if(xml.contains("<!") || xml.indexOf('\uFFFD')>=0)throw new IOException();
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        var parser=factory.newDocumentBuilder();
        parser.setEntityResolver((publicId,systemId)->{throw new org.xml.sax.SAXException("External reference");});
        return parser.parse(new InputSource(new StringReader(xml))).getElementsByTagNameNS("*",tag);
    }
    public static List<Row> read(InputStream input)throws Exception{
        Set<String> seen=new HashSet<>();
        return readRows(input,new String[]{"الباركود","الصنف","الوحدة","التكلفة","التجزئة","الجملة","المخزن","الكمية الافتتاحية"},1000,1,(values,n)->{
            Row item=new Row(values,n);
            if(!seen.add(item.barcode.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException();
            return item;
        });
    }

    static <T> List<T> readRows(InputStream input,String[] header,int limit,int firstNumber,
                               java.util.function.BiFunction<String[],Integer,T> parse)throws Exception{
        String[] english=firstNumber==1 ?
                new String[]{"Barcode","Product","Unit","Cost","Retail","Wholesale","Warehouse","Opening quantity"} :
                new String[]{"Name","Type","Phone","Address","Receivable","Payable"};
        return readRows(input,header,english,limit,firstNumber,parse);
    }

    static <T> List<T> readRows(InputStream input,String[] header,String[] english,int limit,int firstNumber,
                               java.util.function.BiFunction<String[],Integer,T> parse)throws Exception{
        byte[] sheet=null,strings=null;
        int total=0,entries=0;
        try(ZipInputStream zip=new ZipInputStream(input)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(++entries>100)throw new IOException();
                String path=e.getName();
                boolean data=path.equals("xl/worksheets/sheet1.xml"), shared=path.equals("xl/sharedStrings.xml");
                if(path.startsWith("xl/worksheets/sheet")&&!data)throw new IOException();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] block=new byte[8192];
                for(int n;(n=zip.read(block))!=-1;){
                    total+=n;
                    if(total>4194304)throw new IOException();
                    if(data || shared || path.equals("xl/workbook.xml"))bytes.write(block,0,n);
                }
                if(firstNumber==0 && path.equals("xl/workbook.xml")){
                    var settings=nodes(bytes.toByteArray(),"workbookPr");
                    for(int i=0;i<settings.getLength();i++){
                        String mode=((Element)settings.item(i)).getAttribute("date1904");
                        if(!mode.isEmpty() && !mode.equals("0") && !mode.equals("false"))throw new IOException();
                    }
                }
                if(data){if(sheet!=null)throw new IOException();sheet=bytes.toByteArray();}
                if(shared){if(strings!=null)throw new IOException();strings=bytes.toByteArray();}
            }
        }
        if(sheet==null)throw new IOException();
        NodeList pool=strings==null?null:nodes(strings,"si");
        NodeList rows=nodes(sheet,"row");
        List<T> result=new ArrayList<>();
        int last=0;
        boolean legacy=false;
        for(int i=0;i<rows.getLength();i++){
            Element row=(Element)rows.item(i);
            int number=Integer.parseInt(row.getAttribute("r"));
            try{
                if(number<=last)throw new IllegalArgumentException();
                last=number;
                String[] values=new String[header.length];
                Arrays.fill(values,"");
                var cells=row.getElementsByTagNameNS("*","c");
                for(int k=0;k<cells.getLength();k++){
                    Element cell=(Element)cells.item(k);
                    if(cell.getElementsByTagNameNS("*","f").getLength()>0)throw new IllegalArgumentException();
                    String value=cell.getTextContent().trim();
                    if(value.isEmpty())continue;
                    String ref=cell.getAttribute("r"),type=cell.getAttribute("t");
                    if(!ref.matches("[A-H]"+number))throw new IllegalArgumentException();
                    int col=ref.charAt(0)-'A';
                    if(col>=values.length || !values[col].isEmpty())throw new IllegalArgumentException();
                    if("s".equals(type))value=pool.item(Integer.parseInt(value)).getTextContent().trim();
                    else if(!"str".equals(type) && !"inlineStr".equals(type) &&
                            (col<firstNumber || !(type.isEmpty() || "n".equals(type))))throw new IllegalArgumentException();
                    values[col]=value;
                }
                if(i==0){
                    legacy=header.length==8 && values[6].isEmpty() && values[7].isEmpty() &&
                            (Arrays.equals(Arrays.copyOf(values,6),Arrays.copyOf(header,6)) ||
                             Arrays.equals(Arrays.copyOf(values,6),Arrays.copyOf(english,6)));
                    if(number!=1 || !(legacy || Arrays.equals(header,values) || Arrays.equals(english,values)))throw new IllegalArgumentException();
                }else if(!String.join("",values).isEmpty()){
                    if(legacy && (!values[6].isEmpty() || !values[7].isEmpty()))throw new IllegalArgumentException();
                    if(result.size()>=limit)throw new IllegalArgumentException();
                    result.add(parse.apply(values,number));
                }
            }catch(RuntimeException invalid){throw new IllegalArgumentException(Integer.toString(number));}
        }
        if(result.isEmpty())throw new IOException();
        return result;
    }
}
