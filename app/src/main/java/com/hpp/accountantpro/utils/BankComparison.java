package com.hpp.accountantpro.utils;

import java.io.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class BankComparison {
    private BankComparison(){}
    public static final class Line {
        public final LocalDate date;
        public final long cents;
        public final String reference;
        public Line(LocalDate date,long cents,String reference){
            this.date=date;
            this.cents=cents;
            this.reference=reference;
        }
        String key(){return date+"/"+cents;}
    }
    public static final class Result {
        public final int category;
        public final Line line;
        public final String ledger;
        Result(int category,Line line,String ledger){
            this.category=category;this.line=line;this.ledger=ledger;
        }
    }
    public static List<Line> read(Reader input) throws IOException {
        BufferedReader in=new BufferedReader(input);
        List<Line> lines=new ArrayList<>();
        String header=in.readLine();
        if(header==null || !"date,amount,reference".equalsIgnoreCase(header.replace("\uFEFF","").trim()))
            throw new IllegalArgumentException();
        for(String text;(text=in.readLine())!=null;){
            if(text.trim().isEmpty())continue;
            if(lines.size()>=20000 || text.length()>256)throw new IllegalArgumentException();
            String[] parts=text.split(",",-1);
            lines.add(parse(parts));
        }
        if(lines.isEmpty())throw new IllegalArgumentException();
        lines.sort(Comparator.comparing(l->l.date));
        return lines;
    }
    private static Line parse(String[] parts){
        if(parts.length!=3 || !parts[1].trim().matches("[+-]?[0-9]{1,14}([.][0-9]{1,2})?") ||
                !parts[0].trim().matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}") ||
                parts[2].length()>256 || parts[2].contains("\n") || parts[2].contains("\r"))
            throw new IllegalArgumentException();
        long cents=new BigDecimal(parts[1].trim()).movePointRight(2).longValueExact();
        if(cents==0)throw new IllegalArgumentException();
        return new Line(LocalDate.parse(parts[0].trim()),cents,parts[2].trim());
    }

    public static List<Line> readFile(byte[] bytes)throws Exception{
        if(bytes.length>2097152)throw new IOException();
        var stream=new ByteArrayInputStream(bytes);
        if(bytes.length<2 || bytes[0]!='P' || bytes[1]!='K')
            return read(new InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8.newDecoder()));
        List<Line> lines=ProductWorkbook.readRows(stream,new String[]{"التاريخ","المبلغ","المرجع"},
                new String[]{"date","amount","reference"},20000,0,(cells,index)->{
                    if(cells[0].matches("[0-9]{1,7}([.]0+)?")){
                        int serial=new BigDecimal(cells[0]).intValueExact();
                        if(serial<61 || serial>2958465)throw new IllegalArgumentException();
                        cells[0]=LocalDate.of(1899,12,30).plusDays(serial).toString();
                    }
                    return parse(cells);
                });
        lines.sort(Comparator.comparing(l->l.date));
        return lines;
    }

    private static Map<String,List<Line>> group(List<Line> lines){
        Map<String,List<Line>> map=new LinkedHashMap<>();
        for(Line line:lines)map.computeIfAbsent(line.key(),k->new ArrayList<>()).add(line);
        return map;
    }
    public static List<Result> compare(List<Line> bank,List<Line> ledger){
        var left=group(bank);
        var right=group(ledger);
        List<Result> results=new ArrayList<>();
        for(Line line:bank){
            var options=right.getOrDefault(line.key(),Collections.emptyList());
            boolean ambiguous=options.size()>1 || left.get(line.key()).size()>1;
            results.add(new Result(ambiguous?2:options.isEmpty()?1:0,line,
                    !ambiguous && options.size()==1?options.get(0).reference:null));
        }
        for(Line line:ledger){
            var options=left.getOrDefault(line.key(),Collections.emptyList());
            if(options.size()!=1 || right.get(line.key()).size()!=1)
                results.add(new Result(options.isEmpty()?3:4,line,null));
        }
        results.sort(Comparator.comparingInt(r->r.category==0?1:0));
        return results;
    }
}
