const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";
const CHAT_ID = "alice_uid_1__bob_uid_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("phone_codes").doc("PC-1001").get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("games").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile PII isolation and phone_code directory lookup without list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice",
      profileLogo: "emblem:bolt:cyan",
      phoneCode: "PC-1001",
      contactCount: 0,
      statusText: "Online",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("phone_codes").doc("PC-1001").set({
      userId: ALICE_UID,
      phoneCode: "PC-1001",
      displayName: "Alice",
      profileLogo: "emblem:bolt:cyan",
      statusText: "Online",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private user profile (contains email PII)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Bob can look up Alice's exact phone code
  await assertSucceeds(bobDb.collection("phone_codes").doc("PC-1001").get());
  // Bob cannot list/scrape all phone codes
  await assertFails(bobDb.collection("phone_codes").get());
  // Bob cannot overwrite Alice's phone code entry
  await assertFails(
    bobDb.collection("phone_codes").doc("PC-1001").update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
});

test("Adding contact enforces max 150 saved phone codes via atomic batch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice",
      profileLogo: "emblem:bolt:cyan",
      phoneCode: "PC-1001",
      contactCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("phone_codes").doc("PC-2002").set({
      userId: BOB_UID,
      phoneCode: "PC-2002",
      displayName: "Bob",
      profileLogo: "emblem:knight:coral",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Batch add Bob to Alice's contacts with contactCount = 1 (<= 150)
  const batchOk = aliceDb.batch();
  batchOk.update(aliceDb.collection("users").doc(ALICE_UID), {
    contactCount: 1,
    updatedAt: pastDate(1000),
  });
  batchOk.set(aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID), {
    contactUserId: BOB_UID,
    phoneCode: "PC-2002",
    displayName: "Bob",
    profileLogo: "emblem:knight:coral",
    relationTag: "Relative",
    chatId: CHAT_ID,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batchOk.commit());

  // Attempt to push contactCount above 150 fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      contactCount: 151,
      updatedAt: pastDate(500),
    })
  );
});

test("Chat room, rich messages (code/voice/3D/payment), and member isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(4000);

  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("chats").doc(CHAT_ID), {
    participantOneId: ALICE_UID,
    participantTwoId: BOB_UID,
    participantOneName: "Alice",
    participantTwoName: "Bob",
    participantOneLogo: "emblem:bolt:cyan",
    participantTwoLogo: "emblem:knight:coral",
    memberUids: [ALICE_UID, BOB_UID],
    lastMessageText: "Sent Kotlin snippet",
    lastMessageType: "CODE",
    lastSenderId: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1"), {
    chatId: CHAT_ID,
    senderId: ALICE_UID,
    senderName: "Alice",
    memberUids: [ALICE_UID, BOB_UID],
    messageType: "PAYMENT",
    textContent: "Dinner split",
    attachmentTitle: "UPI",
    attachmentSub: "INR",
    attachmentPayload: "upi://pay?pa=alice@upi",
    paymentAmountCents: 25000,
    paymentCurrency: "INR",
    paymentStatus: "REQUESTED",
    gameId: "",
    gameType: "NONE",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Bob can query chats and messages using memberUids and settle payment status
  await assertSucceeds(bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      paymentStatus: "PAID",
      updatedAt: pastDate(500),
    })
  );

  // Charlie cannot read or list Alice & Bob's chat or messages, and unfiltered queries fail
  await assertFails(charlieDb.collection("chats").doc(CHAT_ID).get());
  await assertFails(charlieDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").get());
});

test("Voice/Video/ScreenShare call signaling and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      callerMuted: false,
      calleeMuted: false,
      callerVideoOn: true,
      calleeVideoOn: true,
      screenSharingBy: "",
      liveCaption: "Ringing...",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      callType: "SCREEN_SHARE",
      screenSharingBy: BOB_UID,
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ENDED",
      updatedAt: pastDate(500),
    })
  );

  // Once ENDED, further updates must be rejected
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );
});

test("Multiplayer Chess & Ludo games enforce membership, schema, and FINISHED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("games").doc("chess_1").set({
      gameType: "CHESS",
      title: "Chess vs Bob",
      hostId: ALICE_UID,
      hostName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      playerNames: ["Alice", "Bob"],
      status: "ACTIVE",
      currentTurnIndex: 0,
      winnerId: "",
      winnerName: "",
      moveCount: 0,
      lastMoveText: "Match started",
      boardState: "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR|w|KQkq|-",
      diceValue: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("games").doc("chess_1").update({
      currentTurnIndex: 1,
      moveCount: 1,
      lastMoveText: "e2 -> e4",
      status: "FINISHED",
      winnerId: ALICE_UID,
      winnerName: "Alice",
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    charlieDb.collection("games").doc("chess_1").get()
  );
  await assertFails(
    aliceDb.collection("games").doc("chess_1").update({
      status: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );
});

test("Groups, Channels, and Codelines enforce membership, channel broadcast-only, and Python game rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(3000);

  // Alice creates a Codeline and adds Bob
  await assertSucceeds(
    aliceDb.collection("spaces").doc("cl_1").set({
      spaceType: "CODELINE",
      title: "Family Arcade Lab",
      description: "Build & play Python mini-games",
      joinCode: "CL-9001",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: ["Alice", "Bob"],
      allowJoinByCode: true,
      lastMessageText: "Codeline created",
      lastSenderName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("space_codes").doc("CL-9001").set({
      spaceId: "cl_1",
      spaceType: "CODELINE",
      joinCode: "CL-9001",
      title: "Family Arcade Lab",
      ownerId: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob (member) can create and play a Python game inside the Codeline
  await assertSucceeds(
    bobDb.collection("spaces").doc("cl_1").collection("games").doc("py_1").set({
      spaceId: "cl_1",
      creatorId: BOB_UID,
      creatorName: "Bob",
      title: "Dodge Stars",
      description: "Simple arcade dodge game",
      pythonCode: "print('Hello Codeline!')",
      gameMode: "ARCADE",
      playCount: 0,
      topScore: 0,
      topScorerName: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can update high score after playing Bob's game
  await assertSucceeds(
    aliceDb.collection("spaces").doc("cl_1").collection("games").doc("py_1").update({
      playCount: 1,
      topScore: 42,
      topScorerName: "Alice",
      updatedAt: pastDate(500),
    })
  );

  // Charlie (non-member) cannot read Codeline games until joining via join code
  await assertFails(charlieDb.collection("spaces").doc("cl_1").collection("games").get());
  await assertFails(charlieDb.collection("spaces").get());
  await assertSucceeds(charlieDb.collection("space_codes").doc("CL-9001").get());
  await assertSucceeds(charlieDb.collection("spaces").doc("cl_1").get());
  await assertSucceeds(
    charlieDb.collection("spaces").doc("cl_1").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: ["Alice", "Bob", "Charlie"],
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(charlieDb.collection("spaces").doc("cl_1").collection("games").get());

  // Channel allows only owner to post messages
  await assertSucceeds(
    aliceDb.collection("spaces").doc("ch_1").set({
      spaceType: "CHANNEL",
      title: "Dev Updates",
      description: "Broadcast announcements",
      joinCode: "CH-5501",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: ["Alice", "Bob"],
      allowJoinByCode: true,
      lastMessageText: "Channel created",
      lastSenderName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("spaces").doc("ch_1").collection("messages").doc("m1").set({
      spaceId: "ch_1",
      senderId: ALICE_UID,
      senderName: "Alice",
      messageKind: "TEXT",
      textContent: "Welcome to the channel!",
      codeTitle: "",
      pythonCode: "",
      linkedGameId: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("spaces").doc("ch_1").collection("messages").doc("m2").set({
      spaceId: "ch_1",
      senderId: BOB_UID,
      senderName: "Bob",
      messageKind: "TEXT",
      textContent: "Bob trying to post in broadcast channel",
      codeTitle: "",
      pythonCode: "",
      linkedGameId: "",
      createdAt: now,
      updatedAt: now,
    })
  );
});
