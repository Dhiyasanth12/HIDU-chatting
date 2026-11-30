const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);
const pastDate = () => new Date(Date.now() - 2000);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated caller cannot read users, profiles, posts, conversations, calls, or device_tokens", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("profiles").where("isDeactivated", "==", false).get());
  await assertFails(unauthDb.collection("posts").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("device_tokens").doc("tok_1").get());
});

test("Google UserAccount PII Isolation: Bob cannot read or write Alice's private Google account doc", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice Rivera",
      photoUrl: "https://lh3.googleusercontent.com/alice",
      emailVerified: true,
      activeProfileId: "prof_alice_1",
      profileCount: 1,
      isDarkMode: true,
      isOnline: true,
      lastSeenAtMillis: Date.now(),
      activeSessionIds: ["sess_1"],
      notificationSoundEnabled: true,
      notificationVibrationEnabled: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Presence heartbeat update by owner succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isOnline: false,
      lastSeenAtMillis: Date.now(),
      activeSessionIds: [],
      updatedAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).set({
      userId: BOB_UID,
      email: "bob@gmail.com",
      emailVerified: true,
      profileCount: 1,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  // Reject unverified email on user account creation
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@gmail.com",
      emailVerified: false,
      profileCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Multi-profile & Presence: Alice creates profile with lastSeenAtMillis; Bob cannot spoof or delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("profiles").doc("prof_alice_1").set({
      ownerUid: ALICE_UID,
      username: "alice_hidu",
      displayName: "Alice",
      bio: "Midnight creator",
      cardTheme: "electric_purple",
      anonymousDiscovery: false,
      isDeactivated: false,
      isOnline: true,
      lastSeenAtMillis: Date.now(),
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      streakDays: 1,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("profiles").doc("prof_spoof").set({
      ownerUid: ALICE_UID,
      username: "spoof_alice",
      displayName: "Spoof",
      cardTheme: "electric_purple",
      anonymousDiscovery: false,
      isDeactivated: false,
      isOnline: true,
      lastSeenAtMillis: Date.now(),
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      streakDays: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(bobDb.collection("profiles").doc("prof_alice_1").delete());
  await assertFails(
    aliceDb.collection("profiles").doc("prof_alice_1").update({
      isAdmin: true,
      updatedAt: pastDate(),
    })
  );
});

test("Conversations & Messages: Delivery/Read receipts work for participants; Charlie is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").set({
      createdByUid: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      participantProfileIds: ["prof_alice_1", "prof_bob_1"],
      isGroup: false,
      chatTheme: "midnight_purple",
      disappearingSeconds: 0,
      lastMessage: "Hey!",
      streakCount: 1,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      conversationId: "conv_1",
      participantUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderProfileId: "prof_alice_1",
      senderName: "Alice",
      text: "Hello HIDU!",
      mediaType: "text",
      deliveredToProfileIds: ["prof_alice_1"],
      readByProfileIds: ["prof_alice_1"],
      expiresAtMillis: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  // Bob can mark delivered & read
  await assertSucceeds(
    bobDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").update({
      deliveredToProfileIds: ["prof_alice_1", "prof_bob_1"],
      readByProfileIds: ["prof_alice_1", "prof_bob_1"],
      updatedAt: pastDate(),
    })
  );

  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("conversations").doc("conv_1").get());
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages").get()
  );
  await assertFails(aliceDb.collection("conversations").get());

  await assertSucceeds(bobDb.collection("conversations").doc("dm_nonexistent_check").get());
  await assertSucceeds(
    bobDb.collection("conversations").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc("conv_1").collection("messages").where("participantUids", "array-contains", BOB_UID).get()
  );
});

test("WebRTC Calls & ICE Candidates: Alice calls Bob, Bob answers & exchanges ICE; Charlie denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Alice creates a ringing video call to Bob
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      calleeUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      callerProfileId: "prof_alice_1",
      calleeProfileId: "prof_bob_1",
      callerName: "Alice",
      callerAvatar: "",
      calleeName: "Bob",
      calleeAvatar: "",
      conversationId: "conv_1",
      callType: "video",
      status: "ringing",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      answerSdp: "",
      durationSeconds: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Alice adds an offer ICE candidate
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").collection("offerCandidates").doc("ice_1").set({
      senderUid: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 udp 2122260223 192.168.1.2 54321 typ host",
      createdAt: pastDate(),
    })
  );

  // Bob reads incoming call, accepts with answer SDP, and adds an answer ICE candidate
  await assertSucceeds(
    bobDb.collection("calls").where("calleeUid", "==", BOB_UID).where("status", "==", "ringing").get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "accepted",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("answerCandidates").doc("ice_2").set({
      senderUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:2 1 udp 2122260223 192.168.1.3 54322 typ host",
      createdAt: pastDate(),
    })
  );

  // Charlie cannot read, modify, or inject ICE candidates into Alice-Bob call
  await assertFails(charlieDb.collection("calls").doc("call_1").get());
  await assertFails(
    charlieDb.collection("calls").doc("call_1").update({ status: "ended", updatedAt: pastDate() })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("offerCandidates").doc("ice_1").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("offerCandidates").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("answerCandidates").doc("ice_spoof").set({
      senderUid: CHARLIE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:spoof",
      createdAt: pastDate(),
    })
  );

  // Charlie cannot spoof a call as Alice
  await assertFails(
    charlieDb.collection("calls").doc("call_spoof").set({
      callerUid: ALICE_UID,
      calleeUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      callerProfileId: "prof_alice_1",
      calleeProfileId: "prof_bob_1",
      callerName: "Alice",
      calleeName: "Bob",
      callType: "voice",
      status: "ringing",
      offerSdp: "v=0",
      durationSeconds: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("FCM Device Tokens: strict owner-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("device_tokens").doc(`${ALICE_UID}_dev1`).set({
      userId: ALICE_UID,
      token: "fcm_token_example_1234567890",
      platform: "android",
      deviceLabel: "Pixel 9",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(aliceDb.collection("device_tokens").doc(`${ALICE_UID}_dev1`).get());
  await assertFails(bobDb.collection("device_tokens").doc(`${ALICE_UID}_dev1`).get());
  await assertFails(bobDb.collection("device_tokens").doc(`${ALICE_UID}_dev1`).delete());
  await assertFails(
    bobDb.collection("device_tokens").doc("spoof_tok").set({
      userId: ALICE_UID,
      token: "spoof_token",
      platform: "android",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Posts, Likes & Comments: aligned queries succeed and cross-user delete fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      ownerUid: ALICE_UID,
      profileId: "prof_alice_1",
      authorUsername: "alice_hidu",
      authorDisplayName: "Alice",
      caption: "Neon night #hidu",
      hashtags: ["hidu"],
      mediaType: "text",
      visibility: "public",
      isReel: false,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("posts").where("visibility", "in", ["public", "close_friends"]).get());
  await assertFails(bobDb.collection("posts").doc("post_1").delete());
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("comments").doc("c_1").set({
      postId: "post_1",
      ownerUid: BOB_UID,
      profileId: "prof_bob_1",
      authorUsername: "bob_beats",
      text: "Fire!",
      createdAt: pastDate(),
    })
  );
});

test("Notifications: supports message/missed_call/like types and strictly scoped to targetOwnerUid", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(
    bobDb.collection("notifications").doc("n_msg").set({
      actorUid: BOB_UID,
      actorProfileId: "prof_bob_1",
      actorUsername: "bob_beats",
      targetOwnerUid: ALICE_UID,
      targetProfileId: "prof_alice_1",
      type: "message",
      message: "Bob: Hey, are you free for a call?",
      conversationId: "conv_1",
      isRead: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    bobDb.collection("notifications").doc("n_missed").set({
      actorUid: BOB_UID,
      actorProfileId: "prof_bob_1",
      actorUsername: "bob_beats",
      targetOwnerUid: ALICE_UID,
      targetProfileId: "prof_alice_1",
      type: "missed_call",
      message: "Missed video call from Bob",
      conversationId: "conv_1",
      callId: "call_1",
      isRead: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertFails(bobDb.collection("notifications").doc("n_msg").get());
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("notifications").where("targetOwnerUid", "==", ALICE_UID).get()
  );
});

test("Profile Credentials: Google recoveryEmail, strict owner-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("profile_credentials").doc("prof_alice_1").set({
      ownerUid: ALICE_UID,
      profileId: "prof_alice_1",
      username: "alice_hidu",
      passwordHash: "dGVzdGhhc2g=",
      passwordSalt: "dGVzdHNhbHQ=",
      recoveryEmail: "alice@gmail.com",
      isLoggedOut: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("profile_credentials").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("profile_credentials").doc("prof_alice_1").update({
      isLoggedOut: true,
      updatedAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("profile_credentials").doc("prof_alice_1").get());
  await assertFails(
    bobDb.collection("profile_credentials").where("ownerUid", "==", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("profile_credentials").doc("prof_alice_1").update({
      isLoggedOut: false,
      updatedAt: pastDate(),
    })
  );
  await assertFails(bobDb.collection("profile_credentials").doc("prof_alice_1").delete());

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("profile_credentials").doc("prof_alice_1").get());
});

test("Username Registry: atomic duplicate prevention, list denied, update denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_unique").get());
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_unique").set({
      username: "alice_unique",
      profileId: "prof_alice_1",
      ownerUid: ALICE_UID,
      createdAt: pastDate(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("usernames").doc("alice_unique").get());
  await assertFails(bobDb.collection("usernames").get());
  await assertFails(
    bobDb.collection("usernames").doc("alice_unique").set({
      username: "alice_unique",
      profileId: "prof_bob_1",
      ownerUid: BOB_UID,
      createdAt: pastDate(),
    })
  );
  await assertFails(bobDb.collection("usernames").doc("alice_unique").delete());
  await assertFails(
    aliceDb.collection("usernames").doc("alice_unique").update({
      profileId: "prof_alice_2",
    })
  );
});
