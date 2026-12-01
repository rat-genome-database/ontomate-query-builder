package edu.mcw.rgd.service;

import java.io.FileInputStream;
import java.net.URI;
import java.text.DateFormat;
import java.text.SimpleDateFormat;

import java.util.Calendar;
import java.util.Properties;


import edu.mcw.rgd.Utils.BasicUtils;
import org.apache.commons.codec.binary.Base64;
import org.apache.hadoop.hbase.util.Bytes;



import edu.mcw.rgd.controller.QueryFormController;



public class HBaseService {
	/*private static final Logger logger = Logger
			.getLogger(QueryFormController.class);*/



	private static String HBASE_REST_SERVICE_HOST= getHbaseServiceProperties().getProperty("HBASE_REST_SERVICE_HOST");
	private static String HBASE_TABLE=getHbaseServiceProperties().getProperty("HBASE_TABLE");

	public static Properties getHbaseServiceProperties(){
		Properties props= new Properties();
		FileInputStream fis=null;
		try{
			fis=new FileInputStream("/data/properties/hbaseService.properties");
			props.load(fis);
		}catch (Exception e){
			e.printStackTrace();
		}
		return props;
	}

	public static String getHbaseField(String Pmid, String column) {
		try {
			String hbaseKey = new StringBuilder(Pmid).reverse().toString();

			URI uri = new URI("http",HBASE_REST_SERVICE_HOST, "/"+HBASE_TABLE+"/"+hbaseKey+"/"+column, null, null);
			String hbaseQueryStr = uri.toASCIIString(); 
			String value = BasicUtils.restGet(hbaseQueryStr, null);
			return value;
		} catch (Exception e) {
		/*	logger.error("Error accessing PubMed HBase at "+HBASE_REST_SERVICE_HOST+"!!!");*/
			e.printStackTrace();
		}
		return null;
	}

	public static void setHbaseField(String Pmid, String column, String value) throws Exception {
		try {
			String hbaseKey = new StringBuilder(Pmid).reverse().toString();
			URI uri = new URI("http",HBASE_REST_SERVICE_HOST, "/"+HBASE_TABLE+"/"+hbaseKey+"/"+column, null, null);
			String xmlData = "<CellSet><Row key=\"" + Bytes.toString(Base64.encodeBase64(Bytes.toBytes(hbaseKey))) + "\"><Cell column=\""+Bytes.toString(Base64.encodeBase64(Bytes.toBytes(column)))+"\">" + Bytes.toString(Base64.encodeBase64(Bytes.toBytes(value)))+"</Cell></Row></CellSet>";

			String hbaseQueryStr = uri.toASCIIString();
			BasicUtils.restPut(hbaseQueryStr, "text/xml", xmlData);
		} catch (Exception e) {
		/*	logger.error("Error accessing PubMed HBase at gray04.rgd.mcw.edu:8080!!!");*/
			throw e;
		}
	}
	public static void main(String[] args) throws Exception {
		DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss");
		Calendar cal = Calendar.getInstance();
		setHbaseField("19176382", "c:z", "93|Jyothi Thota|");
		System.out.println("DONE!!");
	}

}
