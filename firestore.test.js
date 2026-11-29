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

const pastDate = (offsetMs = 2000) => new Date(Date.now() - offsetMs);
const futureDate = (offsetMs = 60000) => new Date(Date.now() + offsetMs);

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("publicUsers").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("conversations").get());
  await assertFails(unauthDb.collection("statuses").get());
  await assertFails(unauthDb.collection("channels").get());
  await assertFails(unauthDb.collection("calls").get());
});

test("PublicUser and PrivateUser PII isolation and profile updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("publicUsers").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      username: "alice_luxe",
      photoURL: "",
      bio: "Hello",
      status: "online",
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Atomic username claim
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_luxe").set({
      uid: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("usernames").doc("alice_luxe").set({
      uid: BOB_UID,
      createdAt: ts,
    })
  );

  // Private user with PII
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice_luxe",
      photoURL: "",
      bio: "Hello",
      blockedUids: [],
      mutedIds: [],
      starredMessageRefs: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read publicUser but NOT Alice's private user doc or contacts
  await assertSucceeds(bobDb.collection("publicUsers").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("contacts").get());

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("publicUsers").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("publicUsers").doc(ALICE_UID).update({
      bio: "Tampered",
      updatedAt: futureDate(),
    })
  );
});

test("Contacts subcollection allows owner-only unfiltered list and rejects cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID).set({
      userId: ALICE_UID,
      contactUserId: BOB_UID,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
});

test("Conversations and Messages enforce membership, denormalized memberUids, and invite joins", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const convId = `dm_${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      group: false,
      participants: [ALICE_UID, BOB_UID],
      lastMessage: "Encrypted message",
      lastMessageType: "text",
      lastMessageSenderId: ALICE_UID,
      lastMessageTime: ts,
      lastMessageEncrypted: true,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scoped query succeeds; unfiltered list fails
  await assertSucceeds(
    bobDb.collection("conversations").where("participants", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("conversations").get());
  await assertFails(charlieDb.collection("conversations").doc(convId).get());

  // Send message mirroring Kotlin payload (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      conversationId: convId,
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      text: "",
      cipherText: "abc123cipher",
      iv: "iv123",
      encrypted: true,
      mediaType: "text",
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      createdAt: ts,
    })
  );

  // Member query using memberUids succeeds; Charlie cannot read Alice/Bob messages or run unfiltered list
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").get()
  );

  // Bob can react or mark read, but cannot edit Alice's text
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      readBy: [ALICE_UID, BOB_UID],
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      text: "Hijacked",
    })
  );

  // Group conversation invite join
  const grpId = "grp_atelier_1";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(grpId).set({
      group: true,
      participants: [ALICE_UID],
      participantRoles: { [ALICE_UID]: "owner" },
      groupName: "Atelier Circle",
      inviteCode: "LUXE2026",
      whoCanSend: "all",
      whoCanEditInfo: "admins",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("groupInvites").doc("LUXE2026").set({
      conversationId: grpId,
      createdBy: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(grpId).update({
      participants: [ALICE_UID, BOB_UID],
      participantRoles: { [ALICE_UID]: "owner", [BOB_UID]: "member" },
      updatedAt: pastDate(1000),
    })
  );
});

test("Statuses, Channels, Calls, Reports, and MediaFiles obey strict ownership and membership rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(4000);

  // Status
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      mediaType: "text",
      text: "Evening update",
      bgColor: "#1B1134",
      audience: "everyone",
      viewers: [],
      expiresAt: futureDate(86400000),
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewers: [BOB_UID],
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("st_1").update({
      text: "Hijacked story",
    })
  );

  // Channel + subscriber + post
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_1").set({
      name: "Atelier Notes",
      description: "Private dispatches",
      ownerId: ALICE_UID,
      adminUids: [ALICE_UID],
      publicChannel: true,
      reactionsEnabled: true,
      subscriberCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("channels").doc("ch_1").collection("subscribers").doc(BOB_UID).set({
      uid: BOB_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("channels").doc("ch_1").update({
      subscriberCount: 2,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_1").collection("posts").doc("p_1").set({
      channelId: "ch_1",
      authorId: ALICE_UID,
      authorName: "Alice",
      text: "Welcome",
      mediaType: "text",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("channels").doc("ch_1").collection("posts").doc("p_2").set({
      channelId: "ch_1",
      authorId: BOB_UID,
      authorName: "Bob",
      text: "Unauthorized post",
      mediaType: "text",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Calls query aligned with participants
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participants: [ALICE_UID, BOB_UID],
      group: false,
      callType: "audio",
      status: "ringing",
      e2eeEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").where("participants", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("calls").get());

  // Reports write-only
  await assertSucceeds(
    bobDb.collection("reports").doc("rep_1").set({
      reporterId: BOB_UID,
      targetType: "user",
      targetId: CHARLIE_UID,
      reason: "Spam",
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").get());

  // MediaFiles (no `id` inside document body)
  await assertSucceeds(
    aliceDb.collection("mediaFiles").doc("media_1").set({
      ownerUid: ALICE_UID,
      fileName: "photo.jpg",
      mimeType: "image/jpeg",
      size: 1200,
      chunkCount: 0,
      inlineData: "AQID",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("mediaFiles").doc("media_2").set({
      id: "media_2",
      ownerUid: ALICE_UID,
      fileName: "photo.jpg",
      mimeType: "image/jpeg",
      size: 1200,
      chunkCount: 0,
      inlineData: "AQID",
      createdAt: ts,
    })
  );

  // WebRTC Call Signaling subcollection
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").collection("signals").doc("sig_offer_1").set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      type: "offer",
      sdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("signals").get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("signals").doc("sig_offer_1").delete()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("signals").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("signals").doc("sig_hack").set({
      fromUid: CHARLIE_UID,
      toUid: BOB_UID,
      type: "offer",
      sdp: "v=0",
      createdAt: ts,
    })
  );

  // Private Channel + Invite Code lookup + subscriber read access
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_priv_1").set({
      name: "Atelier Inner Circle",
      description: "Invite-only",
      ownerId: ALICE_UID,
      adminUids: [ALICE_UID],
      publicChannel: false,
      inviteCode: "CHPRIV1",
      reactionsEnabled: true,
      subscriberCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("channelInvites").doc("CHPRIV1").set({
      channelId: "ch_priv_1",
      createdBy: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("channels").doc("ch_priv_1").get());
  await assertSucceeds(bobDb.collection("channelInvites").doc("CHPRIV1").get());
  await assertSucceeds(
    bobDb.collection("channels").doc("ch_priv_1").collection("subscribers").doc(BOB_UID).set({
      uid: BOB_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("channels").doc("ch_priv_1").get());
});
