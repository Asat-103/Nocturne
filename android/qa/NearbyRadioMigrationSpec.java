package com.nocturne.towns.transport;

import android.content.Context;
import android.os.Looper;
import android.net.ConnectivityManager;
import java.lang.reflect.Constructor;
import java.net.*;
import java.io.*;
import java.util.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Policy and lifecycle regression fixture; no physical radio claims. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class NearbyRadioMigrationSpec {
    @Test public void hintsAndExactPermissionPolicy() throws Exception {
        Assert.assertArrayEquals(new String[0],NearbyRadio.requiredPermissions(NearbyRadio.Mode.LAN));
        Assert.assertArrayEquals(new String[]{"android.permission.NEARBY_WIFI_DEVICES"},NearbyRadio.requiredPermissions(NearbyRadio.Mode.HOTSPOT));
        NearbyRadio.Hint valid=new NearbyRadio.Hint(NearbyRadio.Mode.HOTSPOT,"192.168.49.1","DIRECT-NT-Nocturne-fixture","fixturepass",false);
        Assert.assertEquals("192.168.49.1",valid.address);
        Assert.assertFalse(valid.toString().contains(valid.passphrase));
        for(String address:Arrays.asList("8.8.8.8","192.168.049.1","127.0.0.1","localhost","192.168.49.256"))
            try{new NearbyRadio.Hint(NearbyRadio.Mode.LAN,address,"","",false);Assert.fail(address);}catch(IllegalArgumentException expected){}
        for(String pass:Arrays.asList(null,"short","\u0000fixture-secret","非ascii123456789"))
            try{new NearbyRadio.Hint(NearbyRadio.Mode.HOTSPOT,"192.168.49.1","Fixture",pass,false);Assert.fail("unsafe credential");}catch(IllegalArgumentException expected){}
        try{new NearbyRadio.Hint(NearbyRadio.Mode.LAN,"192.168.49.1","SSID","secret123",false);Assert.fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void generationFenceAndNoNetworkFailure(){
        Context context=RuntimeEnvironment.getApplication();
        NearbyRadio radio=new NearbyRadio(context,()->Collections.emptyList());
        List<String> events=new ArrayList<>();
        NearbyRadio.Callback callback=new NearbyRadio.Callback(){
            public void onReady(NearbyRadio.Link l){events.add("ready");}
            public void onFailure(String code,String message){events.add(code);}
            public void onLost(String msg){events.add("lost");}
        };
        Assert.assertFalse(radio.hasSharedLan());
        radio.host(NearbyRadio.Mode.LAN,callback);
        Assert.assertEquals(List.of("NO_LOCAL_NETWORK"),events);
        radio.close();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(50));
        Assert.assertEquals(List.of("NO_LOCAL_NETWORK"),events);
        radio.join(new NearbyRadio.Hint(NearbyRadio.Mode.LAN,"192.168.49.1","","",false),callback);
        Assert.assertEquals(List.of("NO_LOCAL_NETWORK","LOCAL_NETWORK_UNREACHABLE"),events);
        radio.close();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(50));
        Assert.assertEquals(2,events.size());
    }
    @Test public void offThreadCallsAreMarshalled() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        NearbyRadio radio=new NearbyRadio(context,()->Collections.emptyList());
        List<String> events=Collections.synchronizedList(new ArrayList<>());
        Thread worker=new Thread(()->radio.host(NearbyRadio.Mode.LAN,new NearbyRadio.Callback(){
            public void onReady(NearbyRadio.Link l){events.add("ready");}
            public void onFailure(String code,String message){Assert.assertEquals(Looper.getMainLooper(),Looper.myLooper());events.add(code);}
        }));
        worker.start();worker.join(5000);
        Assert.assertFalse(worker.isAlive());Assert.assertTrue(events.isEmpty());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Assert.assertEquals(List.of("NO_LOCAL_NETWORK"),events);
        radio.close();
    }
    @Test public void socketOwnershipAndEndpointRestrictions()throws Exception{
        // Reflection only for test; constructor visibility stays private/internal.
        Constructor<NearbyRadio.Link> ctor=NearbyRadio.Link.class.getDeclaredConstructor(NearbyRadioPolicy.Candidate.class,InetAddress.class,NearbyRadio.Hint.class);
        ctor.setAccessible(true);
        InetAddress local=InetAddress.getByAddress(new byte[]{127,0,0,1});
        NearbyRadioPolicy.Candidate c=new NearbyRadioPolicy.Candidate("lo",local,8,null,false,false);
        NearbyRadio.Hint hint=new NearbyRadio.Hint(NearbyRadio.Mode.LAN,"192.168.49.1","","",false);
        NearbyRadio.Link host=ctor.newInstance(c,null,hint);
        ServerSocket server=host.openServerSocket(0);
        Socket source=host.openSocket();
        Assert.assertEquals(local,server.getInetAddress());Assert.assertEquals(local,source.getLocalAddress());
        try{host.socketFactory.createSocket("192.168.49.1",80);Assert.fail();}catch(IOException expected){}
        // Java private method vs Kotlin synthetic internal method names.
        java.lang.reflect.Method invalidate=Arrays.stream(NearbyRadio.Link.class.getDeclaredMethods()).filter(m->m.getName().startsWith("invalidate")&&m.getParameterCount()==0).findFirst().orElseThrow();
        invalidate.setAccessible(true);invalidate.invoke(host);
        Assert.assertTrue(server.isClosed());Assert.assertTrue(source.isClosed());
        try{host.openSocket();Assert.fail();}catch(IOException expected){}
        NearbyRadio.Link guest=ctor.newInstance(c,InetAddress.getByAddress(new byte[]{(byte)192,(byte)168,49,1}),hint);
        try{guest.openServerSocket(0);Assert.fail();}catch(IOException expected){}
        try{guest.socketFactory.createSocket("192.168.49.2",80);Assert.fail();}catch(IOException expected){}
        invalidate.invoke(guest);
    }
}
