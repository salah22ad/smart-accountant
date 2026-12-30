package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.data.entities.Partner;
import java.io.InputStream;
import java.util.*;

public final class PartnerWorkbook {
    private PartnerWorkbook() {}

    public static final class Row {
        public final int number;
        public final String name,type,phone,address;
        public final double debit;

        Row(String[] cells,int number){
            this.number=number;
            name=cells[0];
            address=cells[3];
            phone=NumericInputHelper.toAsciiDigits(cells[2]);
            if(name.isEmpty() || name.length()>120 || address.length()>240 ||
                    (!phone.isEmpty() && !phone.matches("[+]?[0-9]{3,20}"))) throw new IllegalArgumentException();
            switch(cells[1].toUpperCase(Locale.ROOT)){
                case "عميل": case "CUSTOMER": type="CUSTOMER"; break;
                case "مورد": case "SUPPLIER": type="SUPPLIER"; break;
                case "مشترك": case "BOTH": type="BOTH"; break;
                default: throw new IllegalArgumentException();
            }
            double due=PartnerOpening.read(cells[4],false);
            double owed=PartnerOpening.read(cells[5],false);
            if(due>0 && owed>0) throw new IllegalArgumentException();
            debit=due-owed;
        }

        public Partner create(){
            Partner p=new Partner();
            p.name=name;
            p.type=type;
            p.phone=phone;
            p.address=address;
            return p;
        }
    }

    public static List<Row> read(InputStream in)throws Exception{
        return ProductWorkbook.readRows(in,new String[]{"الاسم","النوع","الهاتف","العنوان","لنا عليه","له علينا"},
                100,4,Row::new);
    }

    public static final class Index {
        private final Set<String> names=new HashSet<>(),phones=new HashSet<>();
        public Index(List<Partner> existing){
            for(Partner p:existing)add(p.name,p.phone);
        }
        public boolean add(String name,String phone){
            String digits=NumericInputHelper.toAsciiDigits(phone).replaceAll("[^0-9]","");
            boolean unique=names.add(Objects.toString(name,"").trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT));
            return (digits.isEmpty() || phones.add(digits)) && unique;
        }
    }
}
