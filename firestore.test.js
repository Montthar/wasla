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
const EVE_UID = "eve_uid_789";
const ALICE_WASLA_ID = "WSL-A1B2C3";
const ALICE_WASLA_ID_2 = "WSL-X9Y8Z7";
const BOB_WASLA_ID = "WSL-D4E5F6";
const CHAT_ID = "alice_uid_123_bob_uid_456";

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

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("user_cards").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("wasla_directory").doc(ALICE_WASLA_ID).get());
  await assertFails(unauthDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
});

test("User profile enforces 30-day non-repeating Wasla ID rotation and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      waslaId: ALICE_WASLA_ID,
      waslaIdUpdatedAt: now,
      previousWaslaIds: [],
      themeMode: "GREEN",
      avatarColorIndex: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "CYBER_NEON",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "INVALID_THEME",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject premature Wasla ID rotation (< 30 days)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      waslaId: ALICE_WASLA_ID_2,
      waslaIdUpdatedAt: new Date(Date.now() - 500),
      previousWaslaIds: [ALICE_WASLA_ID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Seed an aged profile (> 31 days) to verify 30-day rotation succeeds and blocks repeating old IDs
  const thirtyOneDaysAgo = new Date(Date.now() - 31 * 24 * 60 * 60 * 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "عمر",
      waslaId: BOB_WASLA_ID,
      waslaIdUpdatedAt: thirtyOneDaysAgo,
      previousWaslaIds: ["WSL-OLD001"],
      themeMode: "LIGHT",
      avatarColorIndex: 2,
      createdAt: thirtyOneDaysAgo,
      updatedAt: thirtyOneDaysAgo,
    });
  });

  // Reusing an ID in previousWaslaIds must fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      waslaId: "WSL-OLD001",
      waslaIdUpdatedAt: new Date(Date.now() - 500),
      previousWaslaIds: ["WSL-OLD001", BOB_WASLA_ID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rotating to a brand-new ID after 30 days succeeds
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      waslaId: "WSL-NEW999",
      waslaIdUpdatedAt: new Date(Date.now() - 500),
      previousWaslaIds: ["WSL-OLD001", BOB_WASLA_ID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Spoof" }));
});

test("Wasla directory supports bounded name/ID search, blocks unbounded listing, and UserCard allows live lookup", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("wasla_directory").doc(ALICE_WASLA_ID).set({
      uid: ALICE_UID,
      waslaId: ALICE_WASLA_ID,
      displayName: "أحمد",
      searchableName: "أحمد",
      searchTokens: ["أح", "أحم", "أحمد", "wsl-a1b2c3", "a1b2c3"],
      avatarColorIndex: 2,
      waslaIdUpdatedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("user_cards").doc(ALICE_UID).set({
      uid: ALICE_UID,
      waslaId: ALICE_WASLA_ID,
      displayName: "أحمد",
      avatarColorIndex: 2,
      waslaIdUpdatedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can look up Alice by exact Wasla ID, by bounded token search, or by live UserCard UID
  await assertSucceeds(bobDb.collection("wasla_directory").doc(ALICE_WASLA_ID).get());
  await assertSucceeds(
    bobDb.collection("wasla_directory").where("searchTokens", "array-contains", "أحمد").limit(20).get()
  );
  await assertSucceeds(bobDb.collection("user_cards").doc(ALICE_UID).get());

  // Unbounded directory listing and user_cards listing fail (prevents scraping)
  await assertFails(bobDb.collection("wasla_directory").get());
  await assertFails(bobDb.collection("user_cards").get());

  // Bob cannot overwrite Alice's Wasla ID card or UserCard
  await assertFails(
    bobDb.collection("wasla_directory").doc(ALICE_WASLA_ID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("user_cards").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Friends subcollection supports custom aliases and is owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("friends").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      friendUid: BOB_UID,
      friendWaslaId: BOB_WASLA_ID,
      friendName: "عمر",
      customAlias: "أخي عمر",
      avatarColorIndex: 3,
      chatId: CHAT_ID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).update({
      customAlias: "عمر المهندس",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").get());
});

test("Chats and messages allow participants only and align with Kotlin queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).set({
      participantIds: [ALICE_UID, BOB_UID],
      userAId: ALICE_UID,
      userBId: BOB_UID,
      userAName: "أحمد",
      userBName: "عمر",
      lastMessage: "مرحباً",
      lastSenderId: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").where("participantIds", "array-contains", BOB_UID).get()
  );
  await assertFails(eveDb.collection("chats").get());
  await assertFails(
    eveDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get()
  );
  await assertFails(eveDb.collection("chats").doc(CHAT_ID).get());

  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").set({
      senderId: BOB_UID,
      senderName: "عمر",
      text: "أهلاً بك في وصلة!",
      messageType: "TEXT",
      imageBase64: "",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Image, File, and Voice messages succeed with optional blank text
  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_img").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "",
      messageType: "IMAGE",
      imageBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 900),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_file").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "",
      messageType: "FILE",
      imageBase64: "",
      mediaBase64: "JVBERi0xLjQK",
      fileName: "report.pdf",
      fileMimeType: "application/pdf",
      fileSizeBytes: 1024,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 800),
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_voice").set({
      senderId: BOB_UID,
      senderName: "عمر",
      text: "",
      messageType: "VOICE",
      imageBase64: "",
      mediaBase64: "AAAAHGZ0eXBNNEEg",
      fileName: "voice_note.m4a",
      fileMimeType: "audio/mp4",
      fileSizeBytes: 2400,
      audioDurationMs: 4200,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 750),
    })
  );

  // Oversized file must fail
  await assertFails(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_too_big").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "",
      messageType: "FILE",
      imageBase64: "",
      mediaBase64: "AAAA",
      fileName: "huge.zip",
      fileMimeType: "application/zip",
      fileSizeBytes: 900000,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 700),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      [`reactions.${ALICE_UID}`]: "❤️",
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      [`reactions.${BOB_UID}`]: "😂",
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      hiddenFor: [ALICE_UID],
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      hiddenFor: [ALICE_UID, BOB_UID],
    })
  );

  await assertFails(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      deletedForEveryone: true,
      text: "",
      messageType: "TEXT",
      imageBase64: "",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
    })
  );

  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      deletedForEveryone: true,
      text: "",
      messageType: "TEXT",
      imageBase64: "",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
    })
  );

  await assertFails(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_spoof").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "رسالة مزيفة",
      messageType: "TEXT",
      imageBase64: "",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    eveDb.collection("chats").doc(CHAT_ID).collection("messages")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );

  await assertFails(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_future").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "Future",
      messageType: "TEXT",
      imageBase64: "",
      mediaBase64: "",
      fileName: "",
      fileMimeType: "",
      fileSizeBytes: 0,
      audioDurationMs: 0,
      participantIds: [ALICE_UID, BOB_UID],
      replyToId: "",
      replyToSender: "",
      replyToText: "",
      reactions: {},
      hiddenFor: [],
      deletedForEveryone: false,
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("Wasla bots enforce 'بوت وصلة' suffix, bounded search/browse, and owner-only saved_bots", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Bot ID without 'بوت وصلة' suffix must fail
  await assertFails(
    aliceDb.collection("wasla_bots").doc("bot_bad_1").set({
      creatorUid: ALICE_UID,
      creatorName: "أحمد",
      botName: "بوت الطبخ",
      botWaslaId: "WSL-BOT-1234",
      category: "طبخ",
      shortBio: "وصفات عربية سريعة",
      systemPrompt: "أنت طباخ خبير.",
      welcomeMessage: "أهلاً! اسألني عن أي وصفة.",
      starterPrompts: ["اقترح وجبة سريعة"],
      searchTokens: ["طبخ", "بوت الطبخ"],
      avatarColorIndex: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid bot ending with 'بوت وصلة' succeeds
  await assertSucceeds(
    aliceDb.collection("wasla_bots").doc("bot_cook_1").set({
      creatorUid: ALICE_UID,
      creatorName: "أحمد",
      botName: "شيف وصلة",
      botWaslaId: "chef-بوت وصلة",
      category: "طبخ",
      shortBio: "وصفات عراقية وعربية سريعة",
      systemPrompt: "أنت شيف خبير في الأكلات العراقية والعربية.",
      welcomeMessage: "أهلاً بك! ماذا تود أن تطبخ اليوم؟",
      starterPrompts: ["وصفة دولمة", "عشاء سريع"],
      searchTokens: ["شيف", "شيف وصلة", "chef", "chef-بوت وصلة", "بوت وصلة", "طبخ"],
      avatarColorIndex: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bounded search & latest browse succeed for Bob; unbounded listing fails
  await assertSucceeds(
    bobDb.collection("wasla_bots").where("searchTokens", "array-contains", "شيف").limit(20).get()
  );
  await assertSucceeds(
    bobDb.collection("wasla_bots").orderBy("createdAt", "desc").limit(20).get()
  );
  await assertFails(bobDb.collection("wasla_bots").get());

  // Bob cannot hijack or delete Alice's bot
  await assertFails(
    bobDb.collection("wasla_bots").doc("bot_cook_1").update({ botName: "مسروق", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(bobDb.collection("wasla_bots").doc("bot_cook_1").delete());

  // Bob can save the bot to his own saved_bots list; Alice cannot read Bob's saved_bots
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("saved_bots").doc("bot_cook_1").set({
      botId: "bot_cook_1",
      botName: "شيف وصلة",
      botWaslaId: "chef-بوت وصلة",
      category: "طبخ",
      shortBio: "وصفات عراقية وعربية سريعة",
      systemPrompt: "أنت شيف خبير في الأكلات العراقية والعربية.",
      welcomeMessage: "أهلاً بك! ماذا تود أن تطبخ اليوم؟",
      starterPrompts: ["وصفة دولمة", "عشاء سريع"],
      avatarColorIndex: 2,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("saved_bots").get());
});

test("Statuses enforce audience access, self-only viewedBy updates, and author-only deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("statuses").doc("status_1").set({
      authorUid: ALICE_UID,
      authorName: "أحمد",
      authorWaslaId: ALICE_WASLA_ID,
      avatarColorIndex: 1,
      statusType: "TEXT",
      text: "صباح الخير من وصلة!",
      imageBase64: "",
      backgroundColorIndex: 2,
      allowedUids: [ALICE_UID, BOB_UID],
      viewedBy: [],
      createdAt: now,
    })
  );

  // Bob (in allowedUids) can list & mark his own view; Eve cannot
  await assertSucceeds(
    bobDb.collection("statuses").where("allowedUids", "array-contains", BOB_UID).limit(60).get()
  );
  await assertFails(eveDb.collection("statuses").get());
  await assertFails(eveDb.collection("statuses").doc("status_1").get());

  await assertSucceeds(
    bobDb.collection("statuses").doc("status_1").update({
      viewedBy: [BOB_UID],
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("status_1").update({
      viewedBy: [BOB_UID, EVE_UID],
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("status_1").update({
      text: "تم التعديل",
    })
  );

  // Only Alice can delete her status
  await assertFails(bobDb.collection("statuses").doc("status_1").delete());
  await assertSucceeds(aliceDb.collection("statuses").doc("status_1").delete());
});

test("Voice/Video calls enforce participant isolation, callee answer, ICE candidates, and terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerName: "أحمد",
      callerWaslaId: ALICE_WASLA_ID,
      calleeUid: BOB_UID,
      calleeName: "عمر",
      participantIds: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 12345 2 IN IP4 127.0.0.1\r\n",
      answerSdp: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").where("participantIds", "array-contains", BOB_UID).get()
  );
  await assertFails(eveDb.collection("calls").doc("call_1").get());
  await assertFails(eveDb.collection("calls").where("participantIds", "array-contains", ALICE_UID).get());

  // Caller cannot forge callee's answerSdp
  await assertFails(
    aliceDb.collection("calls").doc("call_1").update({
      answerSdp: "v=0\r\no=- 99999 2 IN IP4 127.0.0.1\r\n",
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Callee answers call
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      answerSdp: "v=0\r\no=- 67890 2 IN IP4 127.0.0.1\r\n",
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // ICE candidates append-only for participants
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").collection("candidates").doc("cand_1").set({
      senderUid: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      sdpMid: "0",
      sdpMLineIndex: 0,
      sdp: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
      createdAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("candidates")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    eveDb.collection("calls").doc("call_1").collection("candidates")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );

  // Ending call locks it permanently
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

