package ru.local.picotuner;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** Minimal, bounded ADB client. Only connects to loopback; never bypasses AUTH. */
public final class LocalAdb {
    private static int code(String s) { return s.charAt(0)|(s.charAt(1)<<8)|(s.charAt(2)<<16)|(s.charAt(3)<<24); }
    private static final int CNXN=code("CNXN"), AUTH=code("AUTH"), OPEN=code("OPEN"), OKAY=code("OKAY"), WRTE=code("WRTE"), CLSE=code("CLSE");
    private static void send(OutputStream o,int cmd,int a,int b,byte[] p) throws IOException {
        int sum=0; for(byte x:p) sum+=x&255;
        o.write(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(cmd).putInt(a).putInt(b).putInt(p.length).putInt(sum).putInt(cmd^0xffffffff).array());
        o.write(p);o.flush();
    }
    private static final class Packet {int cmd,a,b;byte[] data;}
    private static Packet read(DataInputStream in) throws IOException {
        byte[] h=new byte[24];in.readFully(h);ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Packet p=new Packet();p.cmd=b.getInt();p.a=b.getInt();p.b=b.getInt();int n=b.getInt(),sum=b.getInt(),magic=b.getInt();
        if(n<0||n>1024*1024||magic!=(p.cmd^0xffffffff))throw new IOException("Invalid ADB packet");
        p.data=new byte[n];in.readFully(p.data);int actual=0;for(byte x:p.data)actual+=x&255;
        if(sum!=actual)throw new IOException("ADB checksum mismatch");return p;
    }
    public static String shell(String command) throws IOException { return shell(5555,command); }
    public static String shell(int port,String command) throws IOException {
        try(Socket s=new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1",port),2500);s.setSoTimeout(15000);
            OutputStream out=s.getOutputStream();DataInputStream in=new DataInputStream(s.getInputStream());
            send(out,CNXN,0x01000000,4096,"host::\0".getBytes(StandardCharsets.UTF_8));
            Packet p=read(in);
            if(p.cmd==AUTH)throw new IOException("ADB требует авторизацию. Подключите ПК и запустите активацию в PICO Tuner.");
            if(p.cmd!=CNXN)throw new IOException("ADB handshake failed");
            send(out,OPEN,1,0,("shell:"+command+"\0").getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            long deadline=System.nanoTime()+30_000_000_000L;
            while(System.nanoTime()<deadline) {
                p=read(in);
                if(p.cmd==WRTE) {
                    if(result.size()+p.data.length>2*1024*1024)throw new IOException("ADB output too large");
                    result.write(p.data);send(out,OKAY,1,p.a,new byte[0]);
                } else if(p.cmd==CLSE) {
                    send(out,CLSE,1,p.a,new byte[0]);return result.toString("UTF-8").replace("\r","");
                } else if(p.cmd!=OKAY)throw new IOException("Unexpected ADB packet");
            }
            throw new IOException("ADB command timeout");
        }
    }
    public static void main(String[] args)throws Exception {System.out.print(shell(Integer.parseInt(args[0]),args.length>1?args[1]:"id"));}
}
