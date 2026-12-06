# المرحلة 2: إدارة الكتالوج والمنتجات والأقسام (Catalog: Products & Categories)

> **الملف المستهدف:** `docs/superpowers/plans/admin-portal/02-CATALOG-PRODUCTS-AND-CATEGORIES.md`  
> **حالة المرحلة:** تتبع إنجاز المرحلة 1  
> **الهدف:** بناء صفحات إدارة كتالوج المنتجات والأقسام بالكامل (CRUD)، وتمكين الأدمن من إضافة منتجات جديدة بصورها ومخزونها وأسعارها بالجنيه المصري (EGP)، والتحكم في تفعيل أو إيقاف عرض المنتجات.

---

## 🎯 الأهداف والمخرجات الرئيسية

1. **خدمة الـ API المركزية (`adminCatalog.ts`):**
   - ربط كامل ومحكم مع متحكمات الـ Backend: `AdminProductController` و `AdminCategoryController`.
   - دوال جلب المنتجات مع الفلترة، والترقيم (Pagination)، وإنشاء وتعديل وحذف المنتجات والتصنيفات.

2. **صفحة إدارة المنتجات (`/admin/products/page.tsx`):**
   - جدول بيانات تفاعلي فاخر يعرض:
     - الصورة المصغرة الرئيسية للمنتج.
     - الاسم (عربي وإنجليزي) ورمز الـ SKU المميز.
     - القسم التابع له (Category).
     - سعر البيع وسعر التكلفة بالجنيه المصري (EGP).
     - كمية المخزون المتاحة مع تمييز لوني (أخضر = متوفر، أصفر = مخزون منخفض < 5، أحمر = نفذ).
     - مفتاح تفعيل/إيقاف سريع (`Toggle Switch`) لتنشيط أو حجب المنتج عن المتجر بنقرة واحدة.
     - أزرار الإجراءات: تعديل (Edit)، وحذف مع نافذة تأكيد (Delete Confirmation Modal).
   - شريط بحث سريع بالاسم أو الـ SKU، وفلتر لاختيار القسم، وفلتر لحالة المنتج (نشط / معطل).

3. **نافذة/صفحة إضافة وتعديل المنتج (`ProductFormDialog.tsx`):**
   - نموذج متوافق 100% مع `CreateProductRequest.java` في الباك إند:
     - الاسم بالعربي والاسم بالإنجليزي (حقول إلزامية).
     - اختيار القسم من قائمة التصنيفات المحملة مباشرة من السيرفر.
     - الأسعار: سعر البيع وسعر التكلفة مع التحقق من صحة الأرقام.
     - المخزون ورمز الـ SKU (يقبل أحرف وأرقام وشرطات فقط).
     - الوصف بالعربية والإنجليزية.
     - إدارة صور المنتج: إدخال روابط الصور مع تحديد الصورة الرئيسية (`isMain`) وترتيب العرض.

4. **صفحة إدارة الأقسام والتصنيفات (`/admin/categories/page.tsx`):**
   - استعراض الأقسام الحالية مع الرابط الدائم (`slug`).
   - نافذة منبثقة لإضافة وتعديل الأقسام متوافقة مع `CreateCategoryRequest.java`.
   - فحص وتأكيد الحذف لمنع حذف أقسام تحتوي على منتجات نشطة.

---

## 📁 الملفات التي سيتم إنشاؤها وتعديلها

* **إنشاء:**
  * `frontend/src/services/adminCatalog.ts` (خدمة استدعاء الـ APIs للكتالوج)
  * `frontend/src/app/admin/products/page.tsx` (صفحة جدول المنتجات)
  * `frontend/src/components/admin/ProductFormDialog.tsx` (نموذج إضافة/تعديل المنتج)
  * `frontend/src/app/admin/categories/page.tsx` (صفحة جدول وتعديل الأقسام)
  * `frontend/src/components/admin/CategoryFormDialog.tsx` (نموذج إضافة/تعديل القسم)

---

## 🔌 توافق الـ Backend APIs

| العملية | الـ Endpoint | الميثود | متوافق مع DTO |
| :--- | :--- | :--- | :--- |
| جلب المنتجات مرقمة | `/api/admin/products` | `GET` | `PagedAdminProductsResponse` |
| تفاصيل منتج محدد | `/api/admin/products/{productId}` | `GET` | `AdminProductDto` |
| إضافة منتج جديد | `/api/admin/products` | `POST` | `CreateProductRequest` |
| تعديل بيانات منتج | `/api/admin/products/{productId}` | `PUT` | `UpdateProductRequest` |
| تفعيل / تعطيل منتج | `/api/admin/products/{productId}/status` | `PATCH` | `ToggleProductStatusRequest` |
| حذف منتج | `/api/admin/products/{productId}` | `DELETE` | `ApiResponse<Void>` |
| جلب كل الأقسام | `/api/admin/categories` | `GET` | `List<AdminCategoryDto>` |
| إضافة قسم جديد | `/api/admin/categories` | `POST` | `CreateCategoryRequest` |
| تعديل قسم | `/api/admin/categories/{categoryId}` | `PUT` | `UpdateCategoryRequest` |
| حذف قسم | `/api/admin/categories/{categoryId}` | `DELETE` | `ApiResponse<Void>` |

---

## 🧪 خطوات التحقق والاختبار (Verification Steps)

1. **إضافة منتج تجريبي:**
   - فتح شاشة إضافة منتج وكتابة بيانات ساعة أو محفظة فاخرة، والتأكد من إرسال الـ SKU والسعر والصورة.
   - التحقق من نزول المنتج في جدول الأدمن وظهوره الفوري في متجر العملاء.
2. **اختبار مفتاح التبديل السريع (Toggle Status):**
   - إيقاف تفعيل المنتج والتأكد من إرسال طلب `PATCH /status` واختفاء المنتج من متجر الواجهة.
3. **التحقق من صحة المدخلات (Validation):**
   - محاولة إرسال سعر سالب أو SKU مكرر والتأكد من ظهور رسائل التنبيه بوضوح.
