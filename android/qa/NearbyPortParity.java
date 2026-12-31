package com.nocturne.towns.transport;

import com.nocturne.towns.TownNetworkPort.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Same actual local TLS socket adapter fixture against Java/Kotlin port.
 * Key generated only for test. No physical device/radio or relay. */
public final class NearbyPortParity {
    static int checks;
    static void ok(boolean b,String name){if(!b)throw new AssertionError(name);checks++;}
    static <T>T get(CompletableFuture<T> f)throws Exception{return f.get(15,TimeUnit.SECONDS);}
    static void rejected(CompletableFuture<?> f)throws Exception{try{get(f);throw new AssertionError("unexpected success");}catch(ExecutionException expected){checks++;}}
    static class Identity implements NearbyLink.TlsIdentity{
        final SSLContext context;final byte[] pin;
        Identity(Path p)throws Exception{
            KeyStore store=KeyStore.getInstance("PKCS12");try(InputStream in=Files.newInputStream(p)){store.load(in,"testpass".toCharArray());}
            KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(store,"testpass".toCharArray());
            context=SSLContext.getInstance("TLS");context.init(km.getKeyManagers(),null,new SecureRandom());pin=NearbyLink.pinCertificate((X509Certificate)store.getCertificate("fixture"));
        }
        public SSLContext context(){return context;}public byte[] pin(){return pin.clone();}public void close(){}
    }
    static void waitFor(Callable<Boolean> predicate,String name)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(System.nanoTime()<end){if(predicate.call()){checks++;return;}Thread.sleep(25);}throw new AssertionError(name);}
    static Member member(List<Member> list,String name){return list.stream().filter(m->m.name().equals(name)).findFirst().orElseThrow();}
    static Inbound take(BlockingQueue<Inbound> q,String text,boolean group)throws Exception{var m=q.poll(10,TimeUnit.SECONDS);ok(m!=null&&m.text().equals(text)&&m.group()==group&&m.incoming(),"direct/group direction "+text);return m;}
    public static void main(String[] args)throws Exception{
        var address=InetAddress.getByName("127.0.0.1");var endpoint=NearbyLink.Endpoint.of(address,8);
        var host=NearbyTownPort.host(endpoint,new ServerSocket(0,50,address),new Identity(Path.of(args[0])),NearbyLink.RadioHint.lan());
        var one=NearbyTownPort.guest(Socket::new);var two=NearbyTownPort.guest(Socket::new);var rejected=NearbyTownPort.guest(Socket::new);
        var hq=new LinkedBlockingQueue<Inbound>();var oq=new LinkedBlockingQueue<Inbound>();var tq=new LinkedBlockingQueue<Inbound>();
        host.onMessage(hq::add);one.onMessage(oq::add);two.onMessage(tq::add);
        try{
            ok(!host.supportsSocialChat(),"local game only");rejected(host.connect("ST",false));
            get(host.connect("ST",true));get(one.connect("One",true));get(two.connect("Two",true));get(rejected.connect("Replay",true));
            Group group=get(host.createTown("Nearby"));long gid=group.id();ok(group.owner(),"host owner");
            String invite=get(host.createJoinInvite(gid));get(one.joinInvite(invite));get(two.joinInvite(get(host.createJoinInvite(gid))));
            waitFor(()->get(host.members(gid)).size()==3&&get(one.members(gid)).size()==3&&get(two.members(gid)).size()==3,"all roster peers");
            rejected(rejected.joinInvite(invite));ok(get(host.members(gid)).size()==3,"invite un-reusable");
            var hostMembers=get(host.members(gid));long routeOne=member(hostMembers,"One").contactId(),routeHost=member(get(one.members(gid)),"ST").contactId();
            ok(routeOne>0&&routeHost>0&&member(get(one.members(gid)),"Two").contactId()<0,"direct routes host only");
            get(host.sendDirect(routeOne,"NOCTURNE1:private-to-one"));take(oq,"NOCTURNE1:private-to-one",false);ok(tq.poll(200,TimeUnit.MILLISECONDS)==null&&hq.isEmpty(),"private no other recipient");
            get(one.sendDirect(routeHost,"NOCTURNE1:private-to-host"));take(hq,"NOCTURNE1:private-to-host",false);ok(tq.poll(200,TimeUnit.MILLISECONDS)==null,"private no peer broadcast");
            get(one.sendGroup(gid,"NOCTURNE1:public-group"));take(hq,"NOCTURNE1:public-group",true);take(tq,"NOCTURNE1:public-group",true);ok(oq.poll(200,TimeUnit.MILLISECONDS)==null,"no sender echo");
            rejected(one.sendGroup(gid,"normal chat disallowed"));rejected(one.sendDirect(member(get(one.members(gid)),"Two").localMemberId(),"NOCTURNE1:bad-direct"));
            ok(get(host.history(gid)).isEmpty(),"no history");
            String original=member(get(host.members(gid)),"One").memberId();var fld=NearbyTownPort.class.getDeclaredField("client");fld.setAccessible(true);((NearbyLink.Client)fld.get(one)).disconnect();
            waitFor(()->!one.localConnectionReady(),"disconnect surfaced");get(one.resume());waitFor(()->one.localConnectionReady()&&get(host.members(gid)).size()==3,"resume route");
            ok(member(get(host.members(gid)),"One").memberId().equals(original),"stable authenticated identity");
            long resumedRoute=member(get(one.members(gid)),"ST").contactId();get(one.sendDirect(resumedRoute,"NOCTURNE1:after-resume"));take(hq,"NOCTURNE1:after-resume",false);
            ok(tq.poll(200,TimeUnit.MILLISECONDS)==null,"resumed direct still private");
        }finally{rejected.close();two.close();one.close();host.close();}
        System.out.println("Nearby TLS localhost: "+checks+" checks passed");
    }
}
