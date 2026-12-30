package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** File access restricted to explicitly user-shared app-generated JSON/PDF files.
 * No exported access outside URI grants. No arbitrary file reads or writes. */
public final class ShareProvider extends ContentProvider {
    public static final String AUTHORITY="com.pocketgrimoire.nativegrimoire.share";
    private static final Pattern ID=Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern NAME=Pattern.compile("[A-Za-z0-9 ._()\\-]{1,96}");
    @Override public boolean onCreate(){return true;}
    private static String ext(String mime){return "application/pdf".equals(mime)?".pdf":"application/json".equals(mime)?".json":"application/zip".equals(mime)?".zip":null;}
    private static String safeName(String name,String mime) {
        String suffix=ext(mime);if(suffix==null)return null;
        String n=name==null?"Nocturne script":name.replaceAll("[^A-Za-z0-9 ._()\\-]","_").trim();
        if(n.length()>80)n=n.substring(0,80);
        if(n.equals(".")||n.equals("..")||n.isEmpty()||!NAME.matcher(n).matches())n="Nocturne script";
        return n.toLowerCase(Locale.US).endsWith(suffix)?n:n+suffix;
    }
    private static File base(Context c){return new File(c.getCacheDir(),"script_share");}
    public static Uri create(Context c,String mime,String filename,byte[] bytes)throws IOException{
        String name=safeName(filename,mime);
        if(name==null||bytes==null||bytes.length==0||bytes.length>16_000_000)throw new IOException("Invalid file");
        if("application/pdf".equals(mime)&&(bytes.length<5||!new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-")))throw new IOException("Invalid PDF");
        if("application/zip".equals(mime)&&(bytes.length<4||bytes[0]!=80||bytes[1]!=75))throw new IOException("Invalid ZIP");
        File root=base(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cache unavailable");
        File[] old=root.listFiles();
        if(old!=null)for(File dir:old)if(dir.isDirectory()&&System.currentTimeMillis()-dir.lastModified()>86400000L){
            File[] f=dir.listFiles();if(f!=null)for(File item:f)if(item.isFile())item.delete();dir.delete();
        }
        String id=UUID.randomUUID().toString();File dir=new File(root,id);
        if(!dir.mkdir())throw new IOException("Cache unavailable");
        try(FileOutputStream out=new FileOutputStream(new File(dir,name))){out.write(bytes);}
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(id).appendPath(name).build();
    }
    public static void share(Activity a,String mime,String filename,byte[] bytes){
        try {
            Uri uri=create(a,mime,filename,bytes);
            Intent send=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newUri(a.getContentResolver(),safeName(filename,mime),uri));
            a.startActivity(Intent.createChooser(send,"application/zip".equals(mime)?"Export source code":"Share script"));
        }catch(IOException|ActivityNotFoundException e){Toast.makeText(a,"Could not prepare script share",Toast.LENGTH_SHORT).show();}
    }
    private File resolve(Uri uri)throws FileNotFoundException{
        if(!AUTHORITY.equals(uri.getAuthority()))throw new FileNotFoundException();
        List<String> p=uri.getPathSegments();
        if(p.size()!=2||!ID.matcher(p.get(0)).matches()||!NAME.matcher(p.get(1)).matches())throw new FileNotFoundException();
        String name=p.get(1).toLowerCase(Locale.US);
        if(!name.endsWith(".json")&&!name.endsWith(".pdf")&&!name.endsWith(".zip"))throw new FileNotFoundException();
        try{
            File root=base(getContext()).getCanonicalFile();
            File f=new File(new File(root,p.get(0)),p.get(1)).getCanonicalFile();
            if(!f.getPath().startsWith(root.getPath()+File.separator)||!f.isFile())throw new FileNotFoundException();
            return f;
        }catch(IOException e){throw new FileNotFoundException();}
    }
    @Override public String getType(Uri uri){try{String name=resolve(uri).getName().toLowerCase(Locale.US);return name.endsWith(".pdf")?"application/pdf":name.endsWith(".zip")?"application/zip":"application/json";}catch(FileNotFoundException e){return null;}}
    @Override public Cursor query(Uri uri,String[] projection,String sel,String[] args,String sort){
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(cols);
        try{File f=resolve(uri);Object[] values=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))values[i]=f.getName();if(OpenableColumns.SIZE.equals(cols[i]))values[i]=f.length();}cursor.addRow(values);}catch(FileNotFoundException ignored){}
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String sel,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String sel,String[] args){throw new UnsupportedOperationException();}
}
