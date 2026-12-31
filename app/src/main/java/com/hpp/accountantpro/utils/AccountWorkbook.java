package com.hpp.accountantpro.utils;

import java.io.InputStream;
import java.util.*;

public final class AccountWorkbook {
    public final String parent,code,name;
    public final long debit,credit;
    public final int line;
    private AccountWorkbook(String[] v,int n){
        parent=NumericInputHelper.toAsciiDigits(v[0]);
        code=NumericInputHelper.toAsciiDigits(v[1]);
        name=v[2];line=n;
        debit=PayrollMath.cents(v[3]);credit=PayrollMath.cents(v[4]);
        if(!parent.matches("[0-9]+") || !code.matches("[0-9]{3,20}") || !code.startsWith(parent)
                || code.equals(parent) || name.isEmpty() || name.length()>160 || (debit>0 && credit>0)
                || AccountConstants.isSystemCode(code))throw new IllegalArgumentException();
        for(int i=1;i<=code.length();i++)if(AccountConstants.isRestrictedControlCode(code.substring(0,i)))throw new IllegalArgumentException();
    }

    public double opening(String nature){
        if("CREDIT".equals(nature))return (credit-debit)/100d;
        if("DEBIT".equals(nature))return (debit-credit)/100d;
        throw new IllegalArgumentException(String.valueOf(line));
    }

    public static List<AccountWorkbook> read(InputStream input)throws Exception{
        Set<String> codes=new HashSet<>();
        return ProductWorkbook.readRows(input,new String[]{"رمز الأب","رمز الحساب","اسم الحساب","مدين","دائن"},
                new String[]{"Parent","Code","Name","Debit","Credit"},200,3,(v,n)->{
                    AccountWorkbook row=new AccountWorkbook(v,n);
                    if(!codes.add(row.code))throw new IllegalArgumentException();
                    return row;
                });
    }
}
