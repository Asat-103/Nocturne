package com.nocturne.towns;

import java.util.*;
import java.lang.AutoCloseable;

/**
 * Transport-agnostic Java 17 contract. Public projections and durable events are closed, immutable
 * types. Storyteller input and one-shot role reveal are NOT public event payloads or chat messages.
 * This contract is not a wire encoding, network adapter, authentication implementation, or encryption.
 */
public final class TownProtocol {
    private TownProtocol() {}
    static <T> List<T> immutableList(List<T> source){ArrayList<T> copy=new ArrayList<>(source);for(T item:copy)Objects.requireNonNull(item);return Collections.unmodifiableList(copy);}

    public enum Code {
        NOT_AUTHENTICATED, NOT_AUTHORIZED, INVALID_INPUT, REQUEST_CONFLICT,
        STALE_MEMBERSHIP, STALE_GAME, STALE_REVISION, STALE_CURSOR,
        INVITE_INVALID, ALREADY_MEMBER, PARTICIPANT_ACTIVE, GAME_PINNED,
        WRONG_STAGE, NOT_PLAYER, PLAYER_LIMIT, COUNT_MISMATCH, BAG_INVALID,
        TOKEN_UNAVAILABLE, ALREADY_CLAIMED, NOT_CLAIMANT, REVEAL_CONSUMED, UNCLAIMED, STALE_AUTHORITY, REPLICA_CONFLICT, REPLICA_REVOKED
    }
    public static final class Failure extends RuntimeException {
        private final Code code;
        public Failure(Code code) { super(code.name()); this.code=code; }
        public Code code() { return code; }
    }
    /** Outer transport stamp; deliberately excluded from command idempotency fingerprint. */
    public record AuthorityStamp(UUID authorityId,long generation,UUID hostSession) {}
    public record Session(UUID handle) {@Override public String toString(){return "Session[private]";}}
    public record Peer(UUID id, String displayName) {}
    /** Production verifies proof-of-possession/transport identity, not an actor field in a request. */
    public interface AuthVerifier { Peer require(Session session); }

    public enum ScriptKind { FULL, TEENSYVILLE }
    public enum Team { TOWNSFOLK, OUTSIDER, MINION, DEMON, TRAVELLER }
    public enum Stage { JOINING, LOCKED, DRAWING, PLAYING }
    public enum Phase { NIGHT, DAY }
    public enum Winner { GOOD, EVIL, OTHER }
    public enum Change { GAME_CREATED, JOINED, LEFT, LOCKED, PREPARING, BAG_PUBLISHED, CLAIMED,
        PLAY_STARTED, SEATING, PHASE, STATUS }

    /** Complete public script catalogue entry, never the selected bag or a seat assignment. */
    public record PublicCharacter(String id,String name,String team,String ability) {}
    public record ScriptRef(String id, String title, ScriptKind kind,List<PublicCharacter> roster) {
        public ScriptRef { roster=roster==null?Collections.emptyList():immutableList(roster); }
        public ScriptRef(String id,String title,ScriptKind kind){this(id,title,kind,Collections.emptyList());}
    }
    public record Distribution(int townsfolk, int outsiders, int minions, int demons, int travellers) {
        public int total() { return townsfolk+outsiders+minions+demons+travellers; }
        public int count(Team team) {
            return switch(team) {
                case TOWNSFOLK -> townsfolk;
                case OUTSIDER -> outsiders;
                case MINION -> minions;
                case DEMON -> demons;
                case TRAVELLER -> travellers;
            };
        }
    }
    /** Actual role selection is authority-only until explicit game-end publication. */
    public record RoleSpec(String id, String label, Team team) {
        @Override public String toString() { return "RoleSpec[private]"; }
    }

    public sealed interface Command permits CreateTown, InviteMember, AcceptInvite, RemoveMember,
            SendChat, CreateGame, JoinGame, LeaveGame, LockGame, SetBag, SetPrivateBag, UpdatePrivateRole, PublishBag, PublishGardenedBag, ClaimToken,
            StartGame, ReorderSeats, AdvancePhase, SetPublicPhase, SetPublicSeatName, SetSeatStatus, FinishGame, CancelGame, AddTraveller, RemoveTraveller, UpdateTraveller {}
    public record CreateTown(String name) implements Command {}
    public record InviteMember(UUID peerId) implements Command {}
    public record AcceptInvite(UUID inviteId) implements Command {}
    public record RemoveMember(UUID peerId) implements Command {}
    public record SendChat(String text) implements Command {}
    public record CreateGame(String title, ScriptRef script) implements Command {}
    public record JoinGame(UUID gameId) implements Command {}
    public record LeaveGame(UUID gameId) implements Command {}
    public record LockGame(UUID gameId, long expectedRevision, int count) implements Command {}
    public record SetBag(UUID gameId, long expectedRevision, List<RoleSpec> roles, String adjustmentReason) implements Command {
        public SetBag { roles=roles==null?null:immutableList(roles); }
        @Override public String toString() { return "SetBag[private]"; }
    }
    /** Actual character stays ST-only; shown is the character token the recipient sees (e.g. Drunk). */
    public record BagEntry(RoleSpec actual, RoleSpec shown) { @Override public String toString(){return "BagEntry[private]";} }
    public record SetPrivateBag(UUID gameId,long expectedRevision,List<BagEntry> entries,String adjustmentReason) implements Command {
        public SetPrivateBag{entries=entries==null?null:immutableList(entries);}
        @Override public String toString(){return "SetPrivateBag[private]";}
    }
    public record UpdatePrivateRole(UUID gameId,long expectedRevision,UUID peerId,RoleSpec actual) implements Command {
        @Override public String toString(){return "UpdatePrivateRole[private]";}
    }
    public record PublishBag(UUID gameId, long expectedRevision) implements Command {}
    /** Host-only ordered seat assignments. Guests still choose a concealed slot; its role is delivered privately. */
    public record PublishGardenedBag(UUID gameId,long expectedRevision,List<UUID> seats,List<BagEntry> entries,String adjustmentReason) implements Command {
        public PublishGardenedBag { seats=seats==null?null:immutableList(seats);entries=entries==null?null:immutableList(entries); }
        @Override public String toString(){return "PublishGardenedBag[private]";}
    }
    /** No game revision precondition: independent clients may race at the same revision. Authority is atomic per token/member. */
    public record ClaimToken(UUID gameId, UUID tokenId) implements Command {}
    public record StartGame(UUID gameId, long expectedRevision) implements Command {}
    public record ReorderSeats(UUID gameId, long expectedRevision, List<UUID> seatOrder) implements Command {
        public ReorderSeats { seatOrder=seatOrder==null?null:immutableList(seatOrder); }
    }
    public record AdvancePhase(UUID gameId, long expectedRevision) implements Command {}
    public record SetPublicPhase(UUID gameId,long expectedRevision,Phase phase,int cycle) implements Command {}
    public record SetPublicSeatName(UUID gameId,long expectedRevision,UUID peerId,String name) implements Command {}
    public record SetSeatStatus(UUID gameId, long expectedRevision, UUID peerId, boolean alive, boolean deadVoteAvailable) implements Command {}
    /** Late Traveller is assigned explicitly, never drawn from the locked normal bag. Alignment remains ST-only. */
    public record AddTraveller(UUID gameId,long expectedRevision,UUID peerId,PublicCharacter character,boolean evil) implements Command {
        @Override public String toString(){return "AddTraveller[private]";}
    }
    public record RemoveTraveller(UUID gameId,long expectedRevision,UUID peerId) implements Command {}
    public record UpdateTraveller(UUID gameId,long expectedRevision,UUID peerId,PublicCharacter character,boolean evil) implements Command { @Override public String toString(){return "UpdateTraveller[private]";} }
    /** Host-only; never serialize this whole record into a public message. */
    public record TravellerInfo(UUID peerId,PublicCharacter character,boolean evil) {
        @Override public String toString(){return "TravellerInfo[private alignment]";}
    }
    public record FinishGame(UUID gameId, long expectedRevision, Winner winner, boolean publishGrim) implements Command {}
    public record CancelGame(UUID gameId,long expectedRevision) implements Command {}
    /** Town ID null only for CreateTown. Epoch 0 only for create/accept invite. */
    public record Request(UUID requestId, UUID townId, long membershipEpoch, Command command) {
        @Override public String toString() { return "Request[id="+requestId+", town="+townId+", command="+
                (command==null?"null":command.getClass().getSimpleName())+"]"; }
    }
    /** A targeted session operation, never durable group chat or public sync. */
    public record ClaimRequest(UUID requestId, UUID townId, long membershipEpoch, UUID gameId, UUID tokenId) {}

    public sealed interface Reply permits TownCreated, Invitation, Receipt, Claimed {}
    public record TownCreated(UUID townId, long sequence, long membershipEpoch) implements Reply {}
    /** Direct, recipient-bound invite capability. NOT durable chat/public projection. */
    public record Invitation(UUID townId, UUID inviteId, UUID intendedPeer) implements Reply {
        @Override public String toString() { return "Invitation[private, town="+townId+"]"; }
    }
    public record Receipt(long sequence, long membershipEpoch, UUID gameId, long revision) implements Reply {}
    public record Claimed(UUID gameId, UUID tokenId, long sequence, long membershipEpoch, long revision) implements Reply {}
    /** A replay contains a receipt but no second role payload. A lost first response must be resolved by ST. */
    public record ClaimOutcome(Claimed receipt, Optional<EphemeralReveal> reveal) {
        @Override public String toString() { return "ClaimOutcome[receipt="+receipt+", reveal=private]"; }
    }

    public record MemberView(UUID peerId, String displayName, boolean owner) {}
    public record SeatView(UUID peerId, String displayName, boolean alive, boolean deadVoteAvailable, boolean claimed) {}
    public record SlotView(int number,UUID tokenId,boolean claimed) {}
    public record GameView(UUID gameId, UUID storytellerId, String title, ScriptRef script,
                           Stage stage, int lockedCount, long revision,
                           Phase phase, int cycle, List<SeatView> seats, List<UUID> availableTokens,List<SlotView> slots) {
        public GameView { seats=immutableList(seats); availableTokens=immutableList(availableTokens); slots=immutableList(slots); }
    }
    /** Only constructed when ST explicitly publishes the finished Grim. */
    public record PublishedRole(UUID peerId, String roleId, String roleLabel, Team team) {}
    public record ArchiveView(UUID gameId, UUID storytellerId, String title, ScriptRef script,
                              int playerCount, int finalCycle, Winner winner, List<SeatView> seats,
                              Optional<List<PublishedRole>> publishedGrim) {
        public ArchiveView { seats=immutableList(seats); publishedGrim=publishedGrim.map(TownProtocol::immutableList); }
    }
    public sealed interface DurableEvent permits TownOpened, MemberJoined, MemberRemoved, ChatPosted, GameChanged, GameArchived, GameCancelled {}
    public record TownOpened(String name, MemberView owner) implements DurableEvent {}
    public record MemberJoined(MemberView member) implements DurableEvent {}
    public record MemberRemoved(UUID peerId) implements DurableEvent {}
    public record ChatPosted(UUID author, String text) implements DurableEvent {}
    public record GameChanged(Change kind, GameView game) implements DurableEvent {}
    public record GameArchived(ArchiveView archive) implements DurableEvent {}
    public record GameCancelled(UUID gameId, UUID storytellerId, String title, ScriptRef script, int joinedCount) implements DurableEvent {}
    public record EventFrame(UUID townId, long sequence, long membershipEpoch, DurableEvent payload) {}
    public record TownSummary(UUID townId, String name, long membershipEpoch, long sequence) {}
    public record TownView(UUID townId, String name, long membershipEpoch, long sequence,
                           List<MemberView> members, Optional<GameView> pinnedGame,
                           List<ArchiveView> archivedGames) {
        public TownView { members=immutableList(members); archivedGames=immutableList(archivedGames); }
    }
    /** On joining a private town, earliestVisibleSequence prevents automatic exposure of pre-join history. */
    public record CatchUp(long earliestVisibleSequence, long nextCursor, long headSequence,
                          long membershipEpoch, List<EventFrame> events) {
        public CatchUp { events=immutableList(events); }
    }

    /** Separate, ST-only authority projection. Never handed to public rendering, chat or durable sync. */
    public record PrivateSeat(UUID peerId, UUID tokenId, RoleSpec role,RoleSpec shownRole, boolean revealConsumed) {
        @Override public String toString() { return "PrivateSeat[private]"; }
    }
    public record PrivateGrim(UUID townId, UUID gameId, long revision, Distribution standardSplit,
                              List<RoleSpec> selectedBag,List<RoleSpec> shownBag, String adjustmentReason, List<PrivateSeat> assigned) {
        public PrivateGrim { selectedBag=immutableList(selectedBag);shownBag=immutableList(shownBag); assigned=immutableList(assigned); }
        @Override public String toString() { return "PrivateGrim[private, game="+gameId+"]"; }
    }
    /**
     * Not serializable and not cached by command deduplication. The consumer must close it,
     * clear copies/UI immediately and never save in a player Activity Bundle, DB, chat or logs.
     * This is best effort memory hygiene, not a guarantee against rooted/malicious clients/screenshots.
     */
    public static final class EphemeralReveal implements AutoCloseable {
        public static final long REVEAL_MILLIS=7000L;
        private static final java.util.concurrent.ScheduledThreadPoolExecutor TIMER;
        static { TIMER=new java.util.concurrent.ScheduledThreadPoolExecutor(1,r->{Thread t=new Thread(r,"Nocturne-Ephemeral-Reveal");t.setDaemon(true);return t;});TIMER.setRemoveOnCancelPolicy(true); }
        private final char[] id, label;
        private long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(REVEAL_MILLIS);
        private Team team;
        private boolean closed;
        private java.util.concurrent.ScheduledFuture<?> expiration;
        EphemeralReveal(RoleSpec role) { id=role.id().toCharArray(); label=role.label().toCharArray(); team=role.team(); expiration=TIMER.schedule(this::close,REVEAL_MILLIS,java.util.concurrent.TimeUnit.MILLISECONDS); }
        private void open() { if(System.nanoTime()-deadline>=0)close();if(closed)throw new IllegalStateException("Reveal closed"); }
        /** Receiver captures monotonic time at local tap. Never extend original issuance deadline. */
        public synchronized void limitToLocalTap(long tapNanos){if(closed)return;long now=System.nanoTime();long elapsed=now-tapNanos;if(elapsed<0)elapsed=REVEAL_MILLIS*1_000_000L;long left=REVEAL_MILLIS*1_000_000L-elapsed;if(left<=0){close();return;}long current=deadline-now;if(left<current){deadline=now+left;if(expiration!=null)expiration.cancel(false);expiration=TIMER.schedule(this::close,left,java.util.concurrent.TimeUnit.NANOSECONDS);}}

        public synchronized long remainingMillis(){if(closed)return 0;long nanos=deadline-System.nanoTime();if(nanos<=0){close();return 0;}return Math.min(REVEAL_MILLIS,java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(nanos)+1);}
        public synchronized char[] copyRoleId() { open(); return id.clone(); }
        public synchronized char[] copyRoleLabel() { open(); return label.clone(); }
        public synchronized Team team() { open(); return team; }
        /** On background, dismiss, or lifecycle teardown call close immediately, not just at timeout. */
        @Override public synchronized void close() { if(closed)return;Arrays.fill(id,'\0'); Arrays.fill(label,'\0'); team=null; closed=true;if(expiration!=null){expiration.cancel(false);expiration=null;} }
        @Override public String toString() { return "EphemeralReveal[private]"; }
    }

    /** Production adapters must provide authenticated targeted private delivery and durable public catch-up separately. */
    public interface TownTransport {
        /** Directed command-to-authority channel only. NEVER broadcast or sync raw commands
         * (SetBag is private STORYTELLER input). Only DurableEvent payloads form public chat/catch-up.
         * ClaimToken cannot be submitted on this receipt path. Use claimAndReveal. */
        Reply submit(Session session, Request request);
        List<TownSummary> listTowns(Session session);
        TownView snapshot(Session session, UUID town);
        CatchUp catchUp(Session session, UUID town, long afterSequence, int limit);
        PrivateGrim storytellerSnapshot(Session session, UUID town, UUID game);
        ClaimOutcome claimAndReveal(Session session, ClaimRequest request);
    }

    public static Distribution standardSplit(int count, ScriptKind kind) {
        if (kind==null || count<5 || count>(kind==ScriptKind.TEENSYVILLE?7:20)) throw new Failure(Code.PLAYER_LIMIT);
        int base=Math.min(15,count);
        int[][] grid={{3,0,1,1},{3,1,1,1},{5,0,1,1},{5,1,1,1},{5,2,1,1},
            {7,0,2,1},{7,1,2,1},{7,2,2,1},{9,0,3,1},{9,1,3,1},{9,2,3,1}};
        int[] row=grid[base-5]; return new Distribution(row[0],row[1],row[2],row[3],count-base);
    }
}
