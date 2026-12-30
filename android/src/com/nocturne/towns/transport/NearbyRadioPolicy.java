package com.nocturne.towns.transport;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.*;
import java.util.regex.Pattern;

/** Pure, conservative address policy; no discovery traffic, DNS, or internet routing. */
final class NearbyRadioPolicy {
    private NearbyRadioPolicy() {}
    private static final Pattern AP_IFACE=Pattern.compile("(?i)(?:wlan|swlan|softap|ap|wifi|wl)[a-z0-9_.:-]*");

    static Inet4Address numericPrivate(String value) {
        if(value==null||value.length()>15||!value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IllegalArgumentException("Invalid local IPv4 address");
        String[] parts=value.split("\\.");
        byte[] bytes=new byte[4];
        for(int i=0;i<4;i++){int n=Integer.parseInt(parts[i]); if(n>255||(parts[i].length()>1&&parts[i].charAt(0)=='0'))throw new IllegalArgumentException("Invalid local IPv4 address");bytes[i]=(byte)n;}
        try {Inet4Address a=(Inet4Address)InetAddress.getByAddress(bytes);if(!privateIpv4(a))throw new IllegalArgumentException("Local private IPv4 required");return a;}
        catch(UnknownHostException impossible){throw new AssertionError(impossible);}
    }
    static boolean privateIpv4(InetAddress value) {
        if (!(value instanceof Inet4Address))return false;
        byte[] b=value.getAddress();int x=b[0]&255,y=b[1]&255;
        return x==10 || x==172&&y>=16&&y<=31 || x==192&&y==168;
    }
    static boolean usable(InetAddress value,int prefix) {
        if(!privateIpv4(value)||prefix<8||prefix>30)return false;
        byte[] b=value.getAddress();long ip=0;for(byte q:b)ip=(ip<<8)|(q&255);
        long hostMask=(1L<<(32-prefix))-1;long host=ip&hostMask;
        return host!=0&&host!=hostMask;
    }
    static boolean sameSubnet(InetAddress a,int prefix,InetAddress b) {
        if(!usable(a,prefix)||!usable(b,prefix))return false;
        byte[] aa=a.getAddress(),bb=b.getAddress();int bits=prefix;
        for(int i=0;i<4;i++){int n=Math.min(8,bits);if(n==0)break;int mask=(255<<(8-n))&255;if(((aa[i]^bb[i])&mask)!=0)return false;bits-=n;}
        return true;
    }

    static final class Candidate {
        final String iface;
        final InetAddress address;
        final int prefix;
        final Object network; // opaque adapter token; null only for raw hotspot host interface
        final boolean active, localTransport;
        Candidate(String iface,InetAddress address,int prefix,Object network,boolean active,boolean localTransport) {
            this.iface=iface==null?"":iface;this.address=address;this.prefix=prefix;this.network=network;this.active=active;this.localTransport=localTransport;
        }
        String fingerprint(){return iface+"/"+address.getHostAddress();}
    }

    /** LAN requires a confirmed Android Wi-Fi/Ethernet network. Prefer active one; ambiguity fails closed. */
    static Candidate chooseLan(Collection<Candidate> all, InetAddress peer) {
        final ArrayList<Candidate> eligible=new ArrayList<>(), active=new ArrayList<>();
        for(Candidate c:all){if(c==null||!c.localTransport||c.network==null||!usable(c.address,c.prefix))continue;
            if(peer!=null&&(c.address.equals(peer)||!sameSubnet(c.address,c.prefix,peer)))continue;
            eligible.add(c);if(c.active)active.add(c);
        }
        if(active.size()==1)return active.get(0);
        return active.isEmpty()&&eligible.size()==1?eligible.get(0):null;
    }

    /** LOHS has no documented interface getter. Require a unique newly appeared private Wi-Fi/AP address
     * outside every ConnectivityManager network and baseline snapshot; never invent a gateway IP. */
    static Candidate chooseNewHotspot(Collection<Candidate> enumerated,Set<String> baseline,Set<String> managedIfaces) {
        final ArrayList<Candidate> eligible=new ArrayList<>();
        for(Candidate c:enumerated){if(c==null||!usable(c.address,c.prefix)||baseline.contains(c.fingerprint())||managedIfaces.contains(c.iface)||!AP_IFACE.matcher(c.iface).matches())continue;
            eligible.add(c);
        }
        return eligible.size()==1?eligible.get(0):null;
    }
}
