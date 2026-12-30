package com.nocturne.towns;
import java.io.*;import java.util.*;import static com.nocturne.towns.TownProtocol.*;

/** Only already-completed, public local-game archives enter the social chat queue.
 * Publication ID and authenticated social sender isolate deduplication; no live/private role data.
 */
final class SocialArchiveStore {
 record Entry(UUID town,UUID author,UUID publication,ArchiveView archive,boolean pending){}
 private final AtomicTownFile file;private final List<Entry> entries=new ArrayList<>();
 SocialArchiveStore(File dir)throws IOException{file=new AtomicTownFile(new File(dir,"nearby-public-archives.bin"));if(file.exists())file.read(i->{int n=TownCodec.count(i);TownCodec.check(n<=1000,"Too many nearby archives");for(int k=0;k<n;k++){Entry e=new Entry(TownCodec.id(i),TownCodec.id(i),TownCodec.id(i),TownCodec.archive(i),i.readBoolean());validate(e.archive());if(find(e.town(),e.author(),e.publication())!=null)throw new IOException("Duplicate archive publication");entries.add(e);}return true;});}
 static void validate(ArchiveView a)throws IOException{
  if(a==null||a.gameId()==null||a.storytellerId()==null||a.title()==null||a.title().length()>200||a.script()==null||a.winner()==null||a.playerCount()<5||a.playerCount()>20||a.finalCycle()<1||a.seats().size()<a.playerCount()||a.seats().size()>20||a.seats().size()-a.playerCount()>5)throw new IOException("Invalid completed nearby archive");
  Set<UUID> seats=new HashSet<>();for(SeatView s:a.seats())if(s.peerId()==null||s.displayName()==null||!seats.add(s.peerId()))throw new IOException("Invalid archive seat");
  if(a.publishedGrim().isPresent()){List<PublishedRole> roles=a.publishedGrim().get();Set<UUID> ids=new HashSet<>();if(roles.size()!=seats.size())throw new IOException("Invalid explicit final reveal");for(PublishedRole r:roles)if(r==null||r.roleId()==null||r.roleLabel()==null||r.team()==null||!seats.contains(r.peerId())||!ids.add(r.peerId()))throw new IOException("Invalid explicit published assignment");}
 }
 private Entry find(UUID town,UUID author,UUID publication){for(Entry e:entries)if(e.town.equals(town)&&e.author.equals(author)&&e.publication.equals(publication))return e;return null;}
 private void save()throws IOException{file.write(o->{TownCodec.rows(o,entries.size());for(Entry e:entries){TownCodec.uuid(o,e.town);TownCodec.uuid(o,e.author);TownCodec.uuid(o,e.publication);TownCodec.archive(o,e.archive);o.writeBoolean(e.pending);}});}
 synchronized Entry queue(UUID town,UUID author,ArchiveView archive)throws IOException{validate(archive);for(Entry e:entries)if(e.town.equals(town)&&e.author.equals(author)&&e.archive.gameId().equals(archive.gameId())){if(!e.archive.equals(archive))throw new IOException("Conflicting completed archive");return e;}if(entries.size()>=1000)throw new IOException("Archive storage full");Entry e=new Entry(town,author,UUID.randomUUID(),archive,true);entries.add(e);try{save();}catch(IOException x){entries.remove(e);throw x;}return e;}
 synchronized void accept(UUID town,UUID author,UUID publication,ArchiveView archive)throws IOException{validate(archive);Entry old=find(town,author,publication);if(old!=null){if(!old.archive.equals(archive))throw new IOException("Conflicting archive publication");if(old.pending)markSent(old);return;}for(Entry e:entries)if(e.town.equals(town)&&e.author.equals(author)&&e.archive.gameId().equals(archive.gameId())){if(!e.archive.equals(archive))throw new IOException("Conflicting archive game");return;}if(entries.size()>=1000)throw new IOException("Archive storage full");Entry e=new Entry(town,author,publication,archive,false);entries.add(e);try{save();}catch(IOException x){entries.remove(e);throw x;}}
 synchronized void markSent(Entry old)throws IOException{Entry e=find(old.town,old.author,old.publication);if(e==null||!e.pending)return;int i=entries.indexOf(e);entries.set(i,new Entry(e.town,e.author,e.publication,e.archive,false));try{save();}catch(IOException x){entries.set(i,e);throw x;}}
 synchronized List<Entry> pending(UUID town,UUID author){List<Entry> out=new ArrayList<>();for(Entry e:entries)if(e.pending&&e.town.equals(town)&&e.author.equals(author))out.add(e);return Collections.unmodifiableList(out);}
 synchronized List<ArchiveView> archives(UUID town){List<ArchiveView> out=new ArrayList<>();Set<UUID> seen=new HashSet<>();for(Entry e:entries)if(e.town.equals(town)&&seen.add(e.archive.gameId()))out.add(e.archive);return Collections.unmodifiableList(out);}
}
