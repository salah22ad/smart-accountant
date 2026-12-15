# المخطط الهرمي وقواعد الأمان لتطبيق محاسبي متعدد الفروع والمستخدمين (Firestore)

> **المعمارية المعتمدة:** Offline-First (Room كمصدر وحيد للواجهة) + **Outbox Pattern** (رفع بالدفعات عند توفر الإنترنت) + **Delta Timestamp Cursor** (سحب تزايدي) + **Branch Beacon** (مزامنة لحظية بتكلفة قراءة واحدة).

---

## 1. المخطط الهرمي للمجموعات (Collection Hierarchy)

```text
(Root)
├── users/{uid}                              # حسابات جميع المستخدمين (مدراء + موظفين) للتوجيه عند الدخول
│
└── companies/{companyId}                    # وثيقة المنشأة (الاسم، العملة الأساسية، حالة الاشتراك، ownerUid)
    ├── members/{uid}                        # صلاحيات الأعضاء والأدوار والفروع المسموح بها (مرجع قواعد الأمان)
    ├── sync_beacons/{scopeId}               # منارات الإصدارات: "master" و "branch_{branchId}"
    │
    ├── branches/{branchId}                  # الفروع
    ├── warehouses/{warehouseId}             # المخازن (مرتبطة بـ branchId)
    ├── currencies/{currencyId}              # العملات وأسعار الصرف
    ├── accounts/{accountId}                 # شجرة الحسابات والصناديق والبنوك
    ├── products/{productId}                 # الأصناف والوحدات والباركود
    ├── contacts/{contactId}                 # العملاء والموردون
    │
    ├── sales/{saleId}                       # فواتير المبيعات (تحتوي branchId و warehouseId)
    ├── purchases/{purchaseId}               # فواتير المشتريات
    ├── returns/{returnId}                   # مرتجعات المبيعات والمشتريات
    ├── inventory_counts/{countId}           # عمليات الجرد والتسويات المخزنية
    ├── stock_movements/{movementId}         # دفتر حركات المخزون (Append-Only Ledger)
    └── journal_entries/{entryId}            # القيود المحاسبية وحركات الصناديق (Append-Only Ledger)
```

---

## 2. هيكل الوثائق والحقول الإلزامية للمزامنة (Document Schemas)

### أ) الحقول المشتركة الإلزامية في كل وثيقة قابلة للمزامنة
لضمان العمل أوفلاين، ومنع تصادم المعرّفات، ودعم السحب التزايدي والحذف الناعم:

| الحقل | النوع | الوصف |
| :--- | :--- | :--- |
| `id` | `String (UUID)` | معرّف فريد يُولَّد على الجهاز (مثل `UUID.randomUUID()`) وهو نفسه `Document ID` |
| `branchId` | `String` | معرّف الفرع (إلزامي في الفواتير والحركات، واختياري/فارغ في البيانات المشتركة) |
| `warehouseId` | `String` | معرّف المخزن (في المبيعات، المشتريات، المرتجعات، الجرد، وحركات المخزون) |
| `createdBy` | `String (uid)` | معرّف المستخدم الذي أنشأ السجل |
| `deviceId` | `String` | معرّف الجهاز لتجنب إعادة سحب التعديلات التي رفعها نفس الجهاز |
| `clientUpdatedAt` | `Number (ms)` | وقت التعديل المحلي على الجهاز |
| `serverUpdatedAt` | `Timestamp` | `FieldValue.serverTimestamp()` — **المؤشر المعتمد للسحب التزايدي (Delta Cursor)** |
| `isDeleted` | `Boolean` | الحذف الناعم (`false` افتراضياً، و`true` عند الحذف ليصل لبقية الأجهزة) |

---

### ب) وثيقة المستخدم (`users/{uid}`)
```json
{
  "uid": "u_9f8a7b",
  "name": "أحمد محمد",
  "phone": "+967770000000",
  "email": "ahmed@example.com",
  "activeCompanyId": "comp_001",
  "companyIds": ["comp_001"],
  "updatedAt": "SERVER_TIMESTAMP"
}
```

### ج) وثيقة العضو والصلاحيات (`companies/{companyId}/members/{uid}`)
```json
{
  "uid": "u_9f8a7b",
  "name": "أحمد محمد",
  "role": "cashier",
  "isActive": true,
  "branchIds": ["br_main"],
  "permissions": {
    "canSell": true,
    "canPurchase": false,
    "canReturn": false,
    "canViewReports": false,
    "canManageStock": false
  },
  "serverUpdatedAt": "SERVER_TIMESTAMP"
}
```
> **الأدوار المعتمدة (`role`):** `owner` (مالك) | `admin` (مدير عام) | `accountant` (محاسب) | `cashier` (كاشير/موظف فرع).

### د) وثيقة منارة المزامنة (`companies/{companyId}/sync_beacons/{scopeId}`)
- `scopeId = "master"` للبيانات المرجعية (الأصناف، العملات، الحسابات، العملاء، الفروع).
- `scopeId = "branch_{branchId}"` لعمليات فرع محدد.
```json
{
  "salesVer": 142,
  "purchasesVer": 38,
  "returnsVer": 11,
  "stockVer": 191,
  "journalVer": 180,
  "masterVer": 27,
  "lastDeviceId": "dev_abc123",
  "serverUpdatedAt": "SERVER_TIMESTAMP"
}
```

---

## 3. قواعد أمان Firestore (`firestore.rules`)

قواعد جاهزة للإنتاج تضمن:
1. عزل تام بين المنشآت (`companies`).
2. التحقق من أن المستخدم عضو نشط (`isActive == true`) داخل المنشأة.
3. تقييد الكاشير ببيانات فرعه فقط (`branchId in member.branchIds`).
4. منع تعديل أو حذف القيود المحاسبية وحركات المخزون نهائياً بعد ترحيلها (Append-Only).
5. قصر إدارة الأعضاء والفروع والعملات والمنشأة على `owner` و`admin`.

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    // ========================
    // دوال مساعدة عامة
    // ========================
    function isSignedIn() {
      return request.auth != null;
    }

    function memberPath(companyId) {
      return /databases/$(database)/documents/companies/$(companyId)/members/$(request.auth.uid);
    }

    function hasMemberDoc(companyId) {
      return isSignedIn() && exists(memberPath(companyId));
    }

    function getMember(companyId) {
      return get(memberPath(companyId)).data;
    }

    function isActiveMember(companyId) {
      return hasMemberDoc(companyId) && getMember(companyId).isActive == true;
    }

    function getRole(companyId) {
      return getMember(companyId).role;
    }

    function isOwner(companyId) {
      return isActiveMember(companyId) && getRole(companyId) == 'owner';
    }

    function isAdminOrOwner(companyId) {
      return isActiveMember(companyId) && (getRole(companyId) in ['owner', 'admin']);
    }

    function isAccountantOrHigher(companyId) {
      return isActiveMember(companyId) && (getRole(companyId) in ['owner', 'admin', 'accountant']);
    }

    // التحقق من صلاحية الوصول للفرع (المدير والمحاسب يصلان لكل الفروع، والكاشير لفروعه فقط)
    function canAccessBranch(companyId, branchId) {
      return isAccountantOrHigher(companyId) ||
             (isActiveMember(companyId) &&
              branchId is string &&
              getMember(companyId).branchIds is list &&
              branchId in getMember(companyId).branchIds);
    }

    // التحقق من وجود الطابع الزمني للخادم لدعم السحب التزايدي
    function hasValidServerTimestamp() {
      return request.resource.data.serverUpdatedAt == request.time;
    }

    // ========================
    // 1. مجموعة المستخدمين (Root)
    // ========================
    match /users/{uid} {
      allow read: if isSignedIn() && request.auth.uid == uid;
      allow create, update: if isSignedIn() && request.auth.uid == uid;
      allow delete: if false;
    }

    // ========================
    // 2. مجموعة المنشآت (Root)
    // ========================
    match /companies/{companyId} {
      allow read: if isActiveMember(companyId);

      // إنشاء منشأة جديدة: يُسمح لأي مستخدم مسجّل بشرط أن يكون هو ownerUid
      allow create: if isSignedIn() && request.resource.data.ownerUid == request.auth.uid;

      // تعديل بيانات المنشأة: المالك أو المدير فقط (ومنع تغيير ownerUid إلا من المالك)
      allow update: if isAdminOrOwner(companyId) &&
                       (request.resource.data.ownerUid == resource.data.ownerUid || isOwner(companyId));

      // منع الحذف المباشر للمنشأة من التطبيق
      allow delete: if false;

      // ------------------------
      // الأعضاء والصلاحيات
      // ------------------------
      match /members/{memberUid} {
        allow read: if isActiveMember(companyId);
        // السماح للمالك بإنشاء وثيقة عضويته الأولى عند تأسيس الشركة، أو للمالك/المدير بإدارة الأعضاء
        allow create: if (isSignedIn() && memberUid == request.auth.uid &&
                          get(/databases/$(database)/documents/companies/$(companyId)).data.ownerUid == request.auth.uid &&
                          request.resource.data.role == 'owner')
                      || isAdminOrOwner(companyId);
        allow update: if isAdminOrOwner(companyId) &&
                         (resource.data.role != 'owner' || isOwner(companyId));
        allow delete: if isOwner(companyId) && memberUid != request.auth.uid;
      }

      // ------------------------
      // منارات المزامنة اللحظية (Beacons)
      // ------------------------
      match /sync_beacons/{scopeId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isActiveMember(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      // ------------------------
      // البيانات المرجعية (فروع، مخازن، عملات، حسابات، أصناف، عملاء)
      // ------------------------
      match /branches/{docId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isAdminOrOwner(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /warehouses/{docId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isAdminOrOwner(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /currencies/{docId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /accounts/{docId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /products/{docId} {
        allow read: if isActiveMember(companyId);
        allow create, update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /contacts/{docId} {
        allow read: if isActiveMember(companyId);
        // السماح للكاشير بإضافة عميل جديد أثناء البيع
        allow create, update: if isActiveMember(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      // ------------------------
      // المبيعات والمرتجعات (معزولة بالفرع)
      // ------------------------
      match /sales/{saleId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create: if canAccessBranch(companyId, request.resource.data.branchId) &&
                         request.resource.data.createdBy == request.auth.uid &&
                         hasValidServerTimestamp();
        // تعديل الفاتورة (مثل الحذف الناعم أو التحديث) محصور بالمحاسب/المدير
        allow update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /returns/{returnId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create: if canAccessBranch(companyId, request.resource.data.branchId) &&
                         request.resource.data.createdBy == request.auth.uid &&
                         hasValidServerTimestamp();
        allow update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      // ------------------------
      // المشتريات والجرد (للمحاسب والمدير أو من لديه صلاحية)
      // ------------------------
      match /purchases/{purchaseId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create, update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      match /inventory_counts/{countId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create, update: if isAccountantOrHigher(companyId) && hasValidServerTimestamp();
        allow delete: if false;
      }

      // ------------------------
      // الدفاتر المحاسبية وحركات المخزون (Append-Only — لا تعديل ولا حذف)
      // ------------------------
      match /stock_movements/{movementId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create: if canAccessBranch(companyId, request.resource.data.branchId) &&
                         request.resource.data.createdBy == request.auth.uid &&
                         hasValidServerTimestamp();
        allow update, delete: if false;
      }

      match /journal_entries/{entryId} {
        allow read: if canAccessBranch(companyId, resource.data.branchId);
        allow create: if canAccessBranch(companyId, request.resource.data.branchId) &&
                         request.resource.data.createdBy == request.auth.uid &&
                         hasValidServerTimestamp();
        allow update, delete: if false;
      }
    }
  }
}
```

---

## 4. الفهارس المركّبة المطلوبة (Composite Indexes)

لتعمل استعلامات السحب التزايدي للموظفين (حسب الفرع + وقت الخادم) بأقصى سرعة دون أخطاء في Firestore، ستحتاج الفهرس المركّب التالي لكل مجموعة عمليات (`sales`, `purchases`, `returns`, `inventory_counts`, `stock_movements`, `journal_entries`):

- **Fields:** `branchId (ASC)` + `serverUpdatedAt (ASC)`

أما استعلامات المدير العام (كل الفروع) فلا تحتاج فهرساً مركّباً لأنها تستخدم `whereGreaterThan("serverUpdatedAt", lastSyncAt)` فقط، وFirestore يفهرس كل حقل منفرد تلقائياً.