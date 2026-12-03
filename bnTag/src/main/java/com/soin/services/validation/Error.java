package com.soin.services.validation;

import java.io.Serializable;

public class Error implements Serializable{

    private String error;
    private String cell;
    
    public Error(String error, String cell){
        this.error=error;
        this.cell=cell;
    }

    public String getError(){
        return this.error;
    }

    public String getCell(){
        return this.cell;
    }

    @Override
    public String toString(){
        return error;
    }

}