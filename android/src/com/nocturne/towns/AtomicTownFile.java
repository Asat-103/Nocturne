package com.nocturne.towns;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Bounded, integrity-checked, app-private local file. Hash detects corruption; it is not encryption or authentication. */
final class AtomicTownFile {
    private static final int MAGIC=0x4e544f57, VERSION=1, MAX_BYTES=64*1024*1024;
    interface Writer{void write(DataOutputStream out)throws IOException;}
    interface Reader<T>{T read(DataInputStream in)throws IOException;}
    final File file;
    AtomicTownFile(File file){this.file=file;}
    boolean exists(){return file.isFile();}
    <T> T read(Reader<T> reader)throws IOException{
        long size=file.length();if(size<44||size>MAX_BYTES+44L)throw new IOException("Invalid local state size");
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC||in.readInt()!=VERSION)throw new IOException("Unsupported local state format");
            int n=in.readInt();if(n<0||n>MAX_BYTES||size!=n+44L)throw new IOException("Corrupt local state length");
            byte[] checksum=new byte[32];in.readFully(checksum);byte[] bytes=new byte[n];in.readFully(bytes);
            try{if(!MessageDigest.isEqual(checksum,hash(bytes)))throw new IOException("Local state checksum mismatch");
                try(DataInputStream payload=new DataInputStream(new ByteArrayInputStream(bytes))){T result=reader.read(payload);if(payload.read()!=-1)throw new IOException("Unconsumed local state");return result;}
            }finally{Arrays.fill(bytes,(byte)0);}
        }
    }
    void write(Writer writer)throws IOException{
        File directory=file.getParentFile();if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create private state directory");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();try(DataOutputStream data=new DataOutputStream(buffer)){writer.write(data);}
        byte[] bytes=buffer.toByteArray();File temp=new File(directory,file.getName()+".pending");
        try{
            if(bytes.length>MAX_BYTES)throw new IOException("Local state limit exceeded; no partial commit");
            try(FileOutputStream fileOut=new FileOutputStream(temp);DataOutputStream data=new DataOutputStream(new BufferedOutputStream(fileOut))){
                data.writeInt(MAGIC);data.writeInt(VERSION);data.writeInt(bytes.length);data.write(hash(bytes));data.write(bytes);data.flush();fileOut.getFD().sync();
            }
            // Same-folder atomic rename; fail closed if unavailable, never truncate good state.
            Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            // Directory fsync is desirable, but unavailable on some Android filesystem/provider combinations.
            // Process-restart semantics are tested; absolute power-loss behavior is not claimed.
            try(FileChannel channel=FileChannel.open(directory.toPath(),StandardOpenOption.READ)){channel.force(true);}catch(IOException|UnsupportedOperationException ignored){}
        }finally{Arrays.fill(bytes,(byte)0);if(temp.exists())temp.delete();}
    }
    private static byte[] hash(byte[] bytes)throws IOException{try{return MessageDigest.getInstance("SHA-256").digest(bytes);}catch(Exception e){throw new IOException("Missing checksum primitive",e);}}
    static final class Lease implements AutoCloseable{
        private final RandomAccessFile file;private final FileLock lock;
        Lease(File path)throws IOException{
            File parent=path.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create local lease directory");
            RandomAccessFile candidate=new RandomAccessFile(path,"rw");FileLock got=null;
            try{got=candidate.getChannel().tryLock();if(got==null)throw new IOException("Authority store already open");}
            catch(OverlappingFileLockException e){candidate.close();throw new IOException("Authority store already open",e);}
            catch(IOException|RuntimeException e){candidate.close();throw e;}
            file=candidate;lock=got;
        }
        @Override public void close()throws IOException{try{lock.release();}finally{file.close();}}
    }
}
