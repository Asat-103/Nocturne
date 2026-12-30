package com.nocturne.towns;

import java.io.*;import java.util.*;import static com.nocturne.towns.TownProtocol.*;

/** Local finished-game history, independent of nearby socket and social core lifetime.
 * Store only already-public completed ArchiveView. Storyteller's explicit final publication
 * is the only path that can include role assignments; there is no player private draw data.
 */
public final class CompletedGameStore implements AutoCloseable {
    public record Saved(UUID socialTown,ArchiveView archive,boolean publicationPending){}
    private final AtomicTownFile file;private final AtomicTownFile.Lease lease;private final List<Saved> games=new ArrayList<>();private boolean closed;
    public CompletedGameStore(File privateDir)throws IOException{
        lease=new AtomicTownFile.Lease(new File(privateDir,"completed-games.lock"));file=new AtomicTownFile(new File(privateDir,"completed-games.bin"));
        try{if(file.exists())file.read(i->{int n=TownCodec.count(i);TownCodec.check(n<=1000,"Too many local completed games");for(int k=0;k<n;k++){Saved g=new Saved(TownCodec.uuid(i),TownCodec.archive(i),i.readBoolean());SocialArchiveStore.validate(g.archive());if(g.publicationPending()&&g.socialTown()==null||find(g.archive().gameId())!=null)throw new IOException("Invalid completed game record");games.add(g);}return true;});}
        catch(IOException|RuntimeException e){lease.close();throw e;}
    }
    private void ready(){if(closed)throw new IllegalStateException("Completed game store closed");}
    private Saved find(UUID game){for(Saved s:games)if(s.archive().gameId().equals(game))return s;return null;}
    private void write()throws IOException{file.write(o->{TownCodec.rows(o,games.size());for(Saved g:games){TownCodec.uuid(o,g.socialTown());TownCodec.archive(o,g.archive());o.writeBoolean(g.publicationPending());}});}
    public synchronized Saved save(UUID socialTown,ArchiveView completed,boolean storytellerPublish)throws IOException{
        ready();SocialArchiveStore.validate(completed);if(storytellerPublish&&socialTown==null)throw new IllegalArgumentException("No social Town selected");Saved prior=find(completed.gameId());
        if(prior!=null){if(!prior.archive().equals(completed)||!Objects.equals(prior.socialTown(),socialTown))throw new IOException("Conflicting completed game");return prior;}
        if(games.size()>=1000)throw new IOException("Completed game storage full");Saved saved=new Saved(socialTown,completed,storytellerPublish);games.add(saved);try{write();}catch(IOException x){games.remove(saved);throw x;}return saved;
    }
    public synchronized List<Saved> all(){ready();return immutableList(new ArrayList<>(games));}
    public synchronized List<Saved> pending(UUID socialTown){ready();List<Saved> out=new ArrayList<>();for(Saved s:games)if(s.publicationPending()&&Objects.equals(socialTown,s.socialTown()))out.add(s);return immutableList(out);}
    public synchronized List<ArchiveView> archives(UUID socialTown){ready();List<ArchiveView> out=new ArrayList<>();for(Saved s:games)if(Objects.equals(socialTown,s.socialTown()))out.add(s.archive());return immutableList(out);}
    /** Mark only after social client's own durable queue accepted the exact archive, not network delivery. */
    public synchronized void markQueued(UUID gameId,UUID socialTown)throws IOException{ready();Saved old=find(gameId);if(old==null||!old.publicationPending()||!Objects.equals(old.socialTown(),socialTown))return;int index=games.indexOf(old);games.set(index,new Saved(old.socialTown(),old.archive(),false));try{write();}catch(IOException e){games.set(index,old);throw e;}}
    @Override public synchronized void close()throws IOException{if(!closed){closed=true;lease.close();}}
}
