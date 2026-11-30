<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import JsBarcode from 'jsbarcode'
const rows = ref([])
const orders = ref([])
const salesOrders=ref([])
const customers = ref([])
const finance = ref([])
const skus = ref([])
const boms=ref([])
const styles = ref([]), materials = ref([]), suppliers = ref([]), colors = ref([]), sizes = ref([])
const productionLines=ref([]),lots=ref([]),operations=ref([]),inspections=ref([])
const moduleRows = ref([])
const dashboardSummary=ref(null)
const excelReports=[['sales','销售订单'],['samples','样板开发'],['materials','领用消耗'],['production','车间产量'],['quality','品检不良'],['wip','在制库存'],['finished','成品库存'],['payroll','计件工资'],['margin','订单成本毛利'],['overdue','逾期订单'],['dormant','呆滞物料']]
const showCreate = ref(false)
const masterKind=ref('款号')
const masterForm=ref({code:'',name:'',category:'',unit:'件',styleId:null,colorId:null,sizeId:null,skuCode:'',barcode:''})
const sampleForm=ref({requestNo:'',customerId:null,styleId:null,requirementText:'',targetDate:''})
const bomForm=ref({styleId:null,colorId:null,sizeId:null,materialId:null,qtyPerPiece:1,lossRate:0})
const purchaseForm=ref({poNo:'',supplierId:null,dueDate:'',materialId:null,orderedQty:1,unitCost:0})
const productionForm=ref({orderNo:'',salesOrderId:null,bomId:null,skuId:null,plannedQty:1})
const receiveForm=ref({materialId:null,supplierId:null,lotNo:'',dyeLot:'',colorId:null,quantity:1,unitCost:0})
const extraForm=ref({productionOrderId:null,materialId:null,quantity:1,reason:''})
const scheduleForm=ref(null)
const reservationForm=ref(null)
const productionResources=ref([])
const resourceForm=ref({type:'TEAM',code:'',name:'',dailyCapacity:100})
const issueForm=ref({productionOrderId:null,materialId:null,lotId:null,quantity:1})
const handoffForm=ref({productionLineId:null,fromOperationId:null,toOperationId:null,quantity:1,barcode:''})
const qcForm=ref({productionLineId:null,inspectionType:'FINAL',inspectedQty:1,passedQty:1,defectCode:''})
const finishedForm=ref({productionLineId:null,skuId:null,quantity:1,qualityInspectionId:null,batchCode:',binCode:'})
const routeForm=ref({styleId:null,versionNo:1,operationIds:[]})
const userForm=ref({username:'',displayName:'',password:'',roleCode:'WORKER'})
const customerForm = ref({code:'',name:'',contact:'',phone:'',currency:'CNY',creditLimit:0})
const orderForm = ref({orderNo:'',customerId:null,dueDate:'',skuId:null,quantity:1,unitPrice:0})
const token = ref(localStorage.getItem('erpToken') || '')
const loginForm = ref({ username: '', password: '', secret: '', displayName: '' })
const loginMode = ref('login')
const errorMessage = ref('')
const active = ref('生产看板')
const loading = ref(false)
const nav = ['生产看板','销售订单','客户档案','基础资料','报价单','样板开发','BOM配方','工艺路线','采购订单','原料收货','原料库存','生产工单','生产条码','产能资源','生产领料','补料审批','工序报工','半成品交接','质量检验','质检统计','成品入库','成品库存','成品批次库位','计件工资','外发加工','应收应付','销售报表','账号管理']
const views = {'生产条码':['production-lines',[['orderNo','工单'],['skuCode','SKU'],['color','颜色'],['size','尺码']]],'成品批次库位':['inventory/finished-batches',[['skuCode','SKU'],['batchCode','批次'],['binCode','库位'],['quantity','数量'],['receivedAt','入库时间']]],'产能资源':['production-resources',[['type','类型'],['code','编码'],['name','名称'],['dailyCapacity','日产能']]],'补料审批':['inventory/extra-material-requests',[['orderNo','工单'],['material','物料'],['quantity','批准申请量'],['reason','原因'],['status','状态']]],'报价单':['quotes',[['quoteNo','报价单号'],['customer','客户'],['status','状态'],['validUntil','有效期']]],'样板开发':['samples',[['requestNo','申请单'],['customer','客户'],['styleNo','款号'],['status','状态'],['latestVersion','版本']]],'BOM配方':['boms',[['styleNo','款号'],['version','版本'],['status','状态'],['lineCount','配方行数']]],'工艺路线':['operation-routes',[['styleNo','款号'],['version','版本'],['sequenceNo','顺序'],['operationName','工序'],['pieceRate','工价']]],'账号管理':['users',[['username','账号'],['displayName','姓名'],['roles','角色'],['active','启用']]],'采购订单':['purchase-orders',[['poNo','采购单'],['supplier','供应商'],['status','状态'],['dueDate','交期'],['orderedQty','采购量'],['receivedQty','已收量']]],'原料收货':['inventory/materials',[['code','物料编码'],['name','物料'],['lotNo','批次'],['dyeLot','缸号'],['availableQty','库存量']]],'原料库存':['inventory/materials',[['code','物料编码'],['name','物料'],['lotNo','批次'],['dyeLot','缸号'],['color','颜色'],['availableQty','可用量']]],'生产领料':['inventory/issues',[['issueNo','领料单号'],['productionOrder','生产单'],['material','物料'],['lotNo','批次'],['quantity','数量'],['status','状态']]],'半成品交接':['wip/handoffs',[['orderNo','生产单'],['fromOperation','移出工序'],['toOperation','接收工序'],['quantity','交接量'],['status','状态'],['createdAt','时间']]],'质量检验':['quality/inspections',[['orderNo','生产单'],['styleNo','款号'],['inspectionType','检验类型'],['inspectedQty','检验数'],['passedQty','合格数'],['result','结果']]],'质检统计':['quality/summary?days=30',[['styleNo','款号'],['operation','工序'],['goodQty','良品'],['defectQty','不良'],['defectRate','不良率%']]],'成品入库':['inventory/finished-receipts',[['receiptNo','入库单号'],['styleNo','款号'],['skuCode','SKU'],['quantity','入库数'],['createdAt','时间']]],'成品库存':['inventory/finished',[['skuCode','SKU'],['styleNo','款号'],['color','颜色'],['size','尺码'],['quantity','库存']]],'外发加工':['subcontract-orders',[['orderNo','外发单'],['factory','外发厂'],['productionOrder','生产单'],['status','状态'],['processingFee','加工费']]],'销售报表':['reports/sales.csv',[]]}
const data = computed(() => active.value === '销售订单' ? salesOrders.value : active.value === '客户档案' ? customers.value : active.value === '应收应付' ? finance.value : active.value === '生产工单' ? orders.value : active.value==='生产看板'||active.value==='工序报工' ? rows.value : moduleRows.value)
const canCreate = computed(()=>['客户档案','销售订单','基础资料','样板开发','BOM配方','采购订单','生产工单','工艺路线','原料收货','生产领料','半成品交接','质量检验','成品入库','账号管理','补料审批','产能资源'].includes(active.value))
const createLabel=computed(()=>({客户档案:'客户',销售订单:'销售订单',基础资料:masterKind.value,样板开发:'打样申请',BOM配方:'BOM版本',采购订单:'采购单',生产工单:'生产工单',工艺路线:'工艺路线',账号管理:'账号',原料收货:'原料收货',生产领料:'领料单',半成品交接:'半成品交接',质量检验:'质检记录',成品入库:'成品入库'}[active.value]||active.value))
async function login() {
  errorMessage.value = ''
  const endpoint = loginMode.value === 'bootstrap' ? '/api/v1/auth/bootstrap' : '/api/v1/auth/login'
  const payload = loginMode.value === 'bootstrap' ? { secret: loginForm.value.secret, username: loginForm.value.username, displayName: loginForm.value.displayName, password: loginForm.value.password } : { username: loginForm.value.username, password: loginForm.value.password }
  try {
    const r = await fetch(endpoint, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) })
    const result = await r.json()
    if (!r.ok) throw new Error(result.message || '登录失败')
    if (loginMode.value === 'bootstrap') loginMode.value = 'login'
    else { token.value = result.token; localStorage.setItem('erpToken', token.value);localStorage.setItem('erpUserId',String(result.userId)); await refresh() }
  } catch (e) { errorMessage.value = e.message }
}
function apiFetch(url) { return fetch(url, { headers: { Authorization: `Bearer ${token.value}` } }) }
async function logout() { try{await fetch('/api/v1/auth/logout',{method:'POST',headers:{Authorization:`Bearer ${token.value}`}})}finally{token.value='';localStorage.removeItem('erpToken');localStorage.removeItem('erpUserId');rows.value=[];orders.value=[];customers.value=[];finance.value=[]} }
async function refresh() {
  loading.value = true
  try {
    const [w,o,c,f,s,so,ds] = await Promise.all([apiFetch('/api/v1/dashboard/wip'),apiFetch('/api/v1/production-orders'),apiFetch('/api/v1/customers'),apiFetch('/api/v1/finance/open-items'),apiFetch('/api/v1/catalog/skus'),apiFetch('/api/v1/orders'),apiFetch('/api/v1/dashboard/summary')])
    rows.value = w.ok ? await w.json() : []
    orders.value = o.ok ? await o.json() : []
    customers.value = c.ok ? await c.json() : []
    finance.value = f.ok ? await f.json() : []
    skus.value = s.ok ? await s.json() : []
    salesOrders.value=so.ok?await so.json():[]
    dashboardSummary.value=ds.ok?await ds.json():null
    const catalogs=await Promise.all(['styles','materials','suppliers','colors','sizes','boms','production-lines','material-lots','operations','quality/inspections'].map(x=>apiFetch('/api/v1/'+x)))
    styles.value=catalogs[0].ok?await catalogs[0].json():[];materials.value=catalogs[1].ok?await catalogs[1].json():[];suppliers.value=catalogs[2].ok?await catalogs[2].json():[];colors.value=catalogs[3].ok?await catalogs[3].json():[];sizes.value=catalogs[4].ok?await catalogs[4].json():[];boms.value=catalogs[5].ok?await catalogs[5].json():[];productionLines.value=catalogs[6].ok?await catalogs[6].json():[];lots.value=catalogs[7].ok?await catalogs[7].json():[];operations.value=catalogs[8].ok?await catalogs[8].json():[];inspections.value=catalogs[9].ok?await catalogs[9].json():[]
  }
  finally { loading.value = false }
  await loadModule()
}
async function loadModule(){if(active.value==='生产看板'||active.value==='工序报工'){moduleRows.value=rows.value;return}if(active.value==='销售订单'){moduleRows.value=salesOrders.value;return}if(active.value==='客户档案'){moduleRows.value=customers.value;return}if(active.value==='生产工单'){moduleRows.value=orders.value;return}if(active.value==='应收应付'){moduleRows.value=finance.value;return}if(active.value==='基础资料'){const u={款号:'styles',颜色:'colors',尺码:'sizes',物料:'materials',供应商:'suppliers',SKU:'catalog/skus'}[masterKind.value];try{const r=await apiFetch('/api/v1/'+u);moduleRows.value=r.ok?await r.json():[]}catch{moduleRows.value=[]}return}const v=views[active.value];if(!v){moduleRows.value=[];return}if(v[0]==='reports/sales.csv'){moduleRows.value=[];return}try{const r=await apiFetch('/api/v1/'+v[0]);moduleRows.value=r.ok?await r.json():[]}catch{moduleRows.value=[]}}
async function selectModule(name){active.value=name;await loadModule()}
async function downloadCsv(report='sales'){if(typeof report!=='string')report='sales';const r=await apiFetch('/api/v1/reports/'+report+'.xlsx');if(!r.ok){ElMessage.error('导出失败');return}const url=URL.createObjectURL(await r.blob());const a=document.createElement('a');a.href=url;a.download=report+'.xlsx';a.click();URL.revokeObjectURL(url)}
function labelFor(row) {
  if(active.value==='生产条码' && row.id) return ['PL-'+row.id,row.orderNo,row.skuCode]
  if(active.value==='原料库存' && row.lotId) return ['ML-'+row.lotId,row.name,row.lotNo]
  if(active.value==='半成品交接' && row.handoffId) return ['WB-'+row.handoffId,row.orderNo,row.toOperation]
  if(active.value==='成品批次库位' && row.id) return ['FB-'+row.id,row.skuCode,row.batchCode+' / '+row.binCode]
  return null
}
function printLabel(row) {
  const [code,title,detail]=labelFor(row)
  const canvas=document.createElement('canvas')
  JsBarcode(canvas,code,{format:'CODE128',width:3,height:88,margin:18,fontSize:22})
  const page=window.open('','_blank','width=450,height=340')
  if(!page){ElMessage.error('请允许打开打印窗口');return}
  const doc=page.document
  doc.title='ERP 标签 '+code
  const css=doc.createElement('style')
  css.textContent='@page{size:60mm 40mm;margin:2mm}body{margin:0;text-align:center;font:11px sans-serif}img{width:54mm;height:auto}p{margin:2mm 0;overflow-wrap:anywhere}'
  doc.head.append(css)
  for(const value of [title,detail]){const text=doc.createElement('p');text.textContent=value||'';doc.body.append(text)}
  const barcode=doc.createElement('img')
  barcode.alt=code
  barcode.onload=()=>page.print()
  doc.body.append(barcode)
  barcode.src=canvas.toDataURL('image/png')
}
async function sendWorkflow(path, method, body) {
  try {
    const response=await fetch('/api/v1'+path,{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+token.value},body:JSON.stringify(body)})
    if(!response.ok) {
      if(response.status===403) throw new Error('当前账号没有操作权限')
      throw new Error('操作失败，请核对单据状态和填写内容')
    }
    ElMessage.success('操作成功')
    await refresh()
    return true
  } catch(error) {
    ElMessage.error(error.message)
    return false
  }
}
function reviewExtra(row,approved) {
  return sendWorkflow('/inventory/extra-material-requests/'+row.id+'/review','POST',{approved})
}
async function openSchedule(row) {
  const response=await apiFetch('/api/v1/production-resources')
  if(!response.ok){ElMessage.error('无法读取产能资源');return}
  productionResources.value=await response.json()
  scheduleForm.value={id:row.id,start:row.plannedStart||'',end:row.plannedEnd||'',priority:row.priority||0,teamId:null,machineId:null}
}
async function saveReservation() {
  if(await sendWorkflow('/inventory/reservations','POST',reservationForm.value)) reservationForm.value=null
}
async function saveSchedule() {
  const {id,start,end,priority,teamId,machineId}=scheduleForm.value
  if(await sendWorkflow('/production-resources/bookings/'+id,'PUT',{start,end,priority,teamId,machineId})) scheduleForm.value=null
}
async function processAction(kind,row){try{let url,body={};if(kind==='release'){url=`/boms/${row.id}/release`}else if(kind==='purchaseApprove'){url=`/purchase-orders/${row.id}/approve`}else{const notes=window.prompt('填写客户确认备注');if(notes===null)return;url=`/samples/${row.id}/decision`;body={result:kind==='sampleOk'?'OK':'NG',notes}}const r=await fetch('/api/v1'+url,{method:'POST',headers:{'Content-Type':'application/json',Authorization:`Bearer ${token.value}`},body:JSON.stringify(body)});const out=await r.json();if(!r.ok)throw new Error(out.message||'操作失败');ElMessage.success('操作成功');await refresh()}catch(e){ElMessage.error(e.message)}}
async function createRecord(){try{let url,body;if(active.value==='客户档案'){url='/customers';body=customerForm.value}else if(active.value==='销售订单'){url='/orders';body={orderNo:orderForm.value.orderNo,customerId:orderForm.value.customerId,currency:'CNY',dueDate:orderForm.value.dueDate,lines:[{skuId:orderForm.value.skuId,quantity:orderForm.value.quantity,unitPrice:orderForm.value.unitPrice}]}}else if(active.value==='基础资料'){url={款号:'/styles',颜色:'/colors',尺码:'/sizes',物料:'/materials',供应商:'/suppliers',SKU:'/skus'}[masterKind.value];body=masterKind.value==='款号'?{styleNo:masterForm.value.code,name:masterForm.value.name,category:masterForm.value.category}:masterKind.value==='SKU'?{styleId:masterForm.value.styleId,colorId:masterForm.value.colorId,sizeId:masterForm.value.sizeId,skuCode:masterForm.value.skuCode,barcode:masterForm.value.barcode}:{code:masterForm.value.code,name:masterForm.value.name,category:masterForm.value.category||'辅料',unit:masterForm.value.unit}}else if(active.value==='样板开发'){url='/samples';body=sampleForm.value}else if(active.value==='BOM配方'){url='/boms';body={styleId:bomForm.value.styleId,lines:[{colorId:bomForm.value.colorId,sizeId:bomForm.value.sizeId,materialId:bomForm.value.materialId,qtyPerPiece:bomForm.value.qtyPerPiece,lossRate:bomForm.value.lossRate}]}}else if(active.value==='账号管理'){url='/users';body=userForm.value}else if(active.value==='工艺路线'){url=`/styles/${routeForm.value.styleId}/routes`;body={styleId:routeForm.value.styleId,versionNo:routeForm.value.versionNo,steps:routeForm.value.operationIds.map((id,index)=>({operationId:id,sequenceNo:(index+1)*10,pieceRate:Number(operations.value.find(x=>x.id===id)?.pieceRate||0)}))}}else if(active.value==='采购订单'){url='/purchase-orders';body={poNo:purchaseForm.value.poNo,supplierId:purchaseForm.value.supplierId,dueDate:purchaseForm.value.dueDate,lines:[{materialId:purchaseForm.value.materialId,orderedQty:purchaseForm.value.orderedQty,unitCost:purchaseForm.value.unitCost}]}}else if(active.value==='工艺路线'){url=`/styles/${routeForm.value.styleId}/routes`;body={styleId:routeForm.value.styleId,versionNo:routeForm.value.versionNo,steps:routeForm.value.operationIds.map((id,index)=>({operationId:id,sequenceNo:(index+1)*10,pieceRate:Number(operations.value.find(x=>x.id===id)?.pieceRate||0)}))}}else if(active.value==='生产工单'){url='/production-orders';body={orderNo:productionForm.value.orderNo,salesOrderId:productionForm.value.salesOrderId,bomId:productionForm.value.bomId,lines:[{skuId:productionForm.value.skuId,plannedQty:productionForm.value.plannedQty}]}}else if(active.value==='原料收货'){url='/inventory/receipts/material';body=receiveForm.value}else if(active.value==='产能资源'){url='/production-resources';body=resourceForm.value}else if(active.value==='补料审批'){url='/inventory/extra-material-requests';body=extraForm.value}else if(active.value==='生产领料'){url='/inventory/issues';body=issueForm.value}else if(active.value==='半成品交接'){url='/wip/handoffs';body=handoffForm.value}else if(active.value==='质量检验'){url='/quality/inspections';body={...qcForm.value,inspectorId:Number(localStorage.getItem('erpUserId')||0)||null}}else{url='/inventory/finished-receipts';body=finishedForm.value}const r=await fetch('/api/v1'+url,{method:'POST',headers:{'Content-Type':'application/json',Authorization:`Bearer ${token.value}`},body:JSON.stringify(body)});const result=await r.json();if(!r.ok)throw new Error(result.message||'保存失败');ElMessage.success('保存成功');showCreate.value=false;await refresh()}catch(e){ElMessage.error(e.message)}}
function columns() {
  if(views[active.value]) return views[active.value][1]
  if(active.value==='基础资料'){const c={款号:[['styleNo','款号'],['name','款式名称'],['category','品类']],颜色:[['code','颜色编码'],['name','颜色']],尺码:[['code','尺码编码'],['name','尺码'],['sortNo','排序']],物料:[['code','物料编码'],['name','名称'],['category','分类'],['unit','单位']],供应商:[['code','供应商编码'],['name','供应商'],['contact','联系人'],['phone','电话']],SKU:[['skuCode','SKU编码'],['styleNo','款号'],['color','颜色'],['size','尺码'],['barcode','条码']]};return c[masterKind.value]}
  if (active.value === '销售订单') return [['orderNo','订单号'],['customer','客户'],['status','状态'],['dueDate','交期'],['version','版本']]
  if (active.value === '客户档案') return [['code','客户编码'],['name','客户名称'],['contact','联系人'],['phone','电话'],['currency','币种']]
  if (active.value === '应收应付') return [['entryNo','单据号'],['partyType','往来类型'],['partyId','往来单位'],['debit','应收'],['credit','应付'],['dueDate','到期日']]
  if (active.value === '生产工单') return [['orderNo','生产单'],['status','状态'],['priority','优先级'],['plannedStart','计划开始'],['plannedEnd','计划交期']]
  return [['orderNo','生产单'],['styleNo','款号'],['operation','当前工序'],['wipQty','在制数量'],['shortage','未领料需求']]
}
onMounted(()=>{if(token.value)refresh()})
</script>
<template><main v-if="!token" class="login"><h1>内衣工厂 ERP</h1><p>登录管理系统</p><el-radio-group v-model="loginMode"><el-radio-button value="login">登录</el-radio-button><el-radio-button value="bootstrap">首次初始化</el-radio-button></el-radio-group><el-input v-model="loginForm.username" placeholder="管理员账号"/><el-input v-if="loginMode==='bootstrap'" v-model="loginForm.displayName" placeholder="显示名称"/><el-input v-if="loginMode==='bootstrap'" v-model="loginForm.secret" placeholder="系统初始化密钥" show-password/><el-input v-model="loginForm.password" placeholder="密码（至少12位）" type="password" show-password/><el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false"/><el-button type="primary" @click="login">{{loginMode==='bootstrap'?'创建管理员':'登录'}}</el-button></main><main v-else class="erp-shell"><header><div><h1>内衣工厂 ERP</h1><p>订单、物料、生产和库存进度</p><el-row v-if="active==='生产看板' && dashboardSummary" :gutter="12" class="kpis"><el-col :span="4"><el-statistic title="今日良品" :value="dashboardSummary.todayProduction.goodQty"/></el-col><el-col :span="4"><el-statistic title="今日不良" :value="dashboardSummary.todayProduction.defectQty"/></el-col><el-col :span="4"><el-statistic title="不良率%" :value="dashboardSummary.todayProduction.defectRate"/></el-col><el-col :span="4"><el-statistic title="在制品" :value="dashboardSummary.wipQty"/></el-col><el-col :span="4"><el-statistic title="成品库存" :value="dashboardSummary.finishedQty"/></el-col><el-col :span="4"><el-statistic title="待发货量" :value="dashboardSummary.pendingShipQty"/></el-col></el-row></div><div><el-button :loading="loading" @click="refresh">刷新数据</el-button><el-button @click="logout">退出登录</el-button></div></header><el-menu class="erp-nav" mode="vertical" aria-label="业务模块" :default-active="active" @select="selectModule"><el-menu-item v-for="item in nav" :key="item" :index="item">{{ item }}</el-menu-item></el-menu><nav class="mobile-nav" aria-label="手机端业务模块">
  <label for="mobile-module">业务模块</label>
  <select id="mobile-module" :value="active" @change="selectModule($event.target.value)">
    <option v-for="item in nav" :key="item" :value="item">{{ item }}</option>
  </select>
</nav><section class="erp-content"><div class="section-head"><h2>{{ active }}</h2><el-select v-if="active==='基础资料'" v-model="masterKind" @change="loadModule" style="width:150px"><el-option v-for="x in ['款号','颜色','尺码','物料','供应商','SKU']" :key="x" :label="x" :value="x"/></el-select><el-button v-if="canCreate" type="primary" @click="showCreate=true">新增{{createLabel}}</el-button><div v-if="active==='销售报表'"><el-button v-for="[name,label] in excelReports" :key="name" @click="downloadCsv(name)">{{label}}</el-button></div></div><el-table :data="data" v-loading="loading" stripe><el-table-column v-for="[prop,label] in columns()" :key="prop" :prop="prop" :label="label" min-width="120"/><el-table-column v-if="['BOM配方','采购订单','样板开发','补料审批','生产工单','成品批次库位','生产条码','原料库存','半成品交接'].includes(active)" label="操作" fixed="right" width="180"><template #default="scope">
  <el-button v-if="labelFor(scope.row)" link @click="printLabel(scope.row)">打印标签</el-button>
  <el-button v-if="active==='成品批次库位' && scope.row.quantity>0" link @click="reservationForm={orderId:null,skuId:scope.row.skuId,batchId:scope.row.id,quantity:1}">预留</el-button>
  <template v-if="active==='补料审批' && scope.row.status==='PENDING'">
    <el-button link @click="reviewExtra(scope.row,true)">通过</el-button>
    <el-button link type="danger" @click="reviewExtra(scope.row,false)">拒绝</el-button>
  </template>
  <el-button v-if="active==='生产工单' && scope.row.status==='PLANNED'" link @click="openSchedule(scope.row)">排产</el-button><el-button v-if="active==='BOM配方'&&scope.row.status==='DRAFT'" link type="primary" @click="processAction('release',scope.row)">发布版本</el-button><el-button v-if="active==='采购订单'&&['OPEN','DRAFT'].includes(scope.row.status)" link type="primary" @click="processAction('purchaseApprove',scope.row)">审批采购</el-button><template v-if="active==='样板开发'&&scope.row.status==='OPEN'"><el-button link type="success" @click="processAction('sampleOk',scope.row)">客户OK</el-button><el-button link type="danger" @click="processAction('sampleNg',scope.row)">客户NG</el-button></template></template></el-table-column></el-table><el-empty v-if="!loading&&!data.length&&active!=='销售报表'" description="暂无记录"/><el-dialog v-model="showCreate" :title="'新增'+createLabel"><template v-if="active==='客户档案'"><el-input v-model="customerForm.code" placeholder="客户编码"/><el-input v-model="customerForm.name" placeholder="客户名称"/><el-input v-model="customerForm.contact" placeholder="联系人"/><el-input v-model="customerForm.phone" placeholder="电话"/></template><template v-else-if="active==='销售订单'"><el-input v-model="orderForm.orderNo" placeholder="订单号"/><el-select v-model="orderForm.customerId" placeholder="选择客户"><el-option v-for="c in customers" :key="c.id" :label="c.code+' · '+c.name" :value="c.id"/></el-select><el-date-picker v-model="orderForm.dueDate" value-format="YYYY-MM-DD" placeholder="交期"/><el-select v-model="orderForm.skuId" placeholder="款号 / 颜色 / 尺码"><el-option v-for="s in skus" :key="s.id" :label="`${s.styleNo} · ${s.color} · ${s.size} (${s.skuCode})`" :value="s.id"/></el-select><el-input-number v-model="orderForm.quantity" :min="1" placeholder="数量"/><el-input-number v-model="orderForm.unitPrice" :min="0" :precision="2" placeholder="单价"/></template><template v-else-if="active==='基础资料'"><template v-if="masterKind==='款号'"><el-input v-model="masterForm.code" placeholder="款号"/><el-input v-model="masterForm.name" placeholder="款式名称"/><el-input v-model="masterForm.category" placeholder="内衣品类"/></template><template v-else-if="masterKind==='SKU'"><el-select v-model="masterForm.styleId" placeholder="款号"><el-option v-for="x in styles" :key="x.id" :label="x.styleNo+' · '+x.name" :value="x.id"/></el-select><el-select v-model="masterForm.colorId" placeholder="颜色"><el-option v-for="x in colors" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-select v-model="masterForm.sizeId" placeholder="尺码"><el-option v-for="x in sizes" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-input v-model="masterForm.skuCode" placeholder="SKU编码"/><el-input v-model="masterForm.barcode" placeholder="条码（留空自动生成）"/></template><template v-else><el-input v-model="masterForm.code" placeholder="编码"/><el-input v-model="masterForm.name" placeholder="名称"/><el-input v-if="masterKind==='物料'" v-model="masterForm.category" placeholder="物料分类"/><el-input v-if="masterKind==='物料'" v-model="masterForm.unit" placeholder="计量单位"/></template></template><template v-else-if="active==='账号管理'"><el-input v-model="userForm.username" placeholder="登录账号"/><el-input v-model="userForm.displayName" placeholder="姓名/工号"/><el-input v-model="userForm.password" type="password" show-password placeholder="初始密码（至少12位）"/><el-select v-model="userForm.roleCode" placeholder="角色"><el-option label="工人" value="WORKER"/><el-option label="组长" value="LEADER"/><el-option label="仓库员" value="WAREHOUSE"/><el-option label="版房" value="SAMPLE"/><el-option label="生产主管" value="SUPERVISOR"/><el-option label="财务" value="FINANCE"/><el-option label="老板" value="BOSS"/></el-select></template><template v-else-if="active==='样板开发'"><el-input v-model="sampleForm.requestNo" placeholder="打样申请单号"/><el-select v-model="sampleForm.customerId" placeholder="客户"><el-option v-for="x in customers" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-select v-model="sampleForm.styleId" placeholder="款号（可空）" clearable><el-option v-for="x in styles" :key="x.id" :label="x.styleNo+' · '+x.name" :value="x.id"/></el-select><el-input v-model="sampleForm.requirementText" placeholder="客户需求"/><el-date-picker v-model="sampleForm.targetDate" value-format="YYYY-MM-DD" placeholder="目标日期"/></template><template v-else-if="active==='BOM配方'"><el-select v-model="bomForm.styleId" placeholder="款号"><el-option v-for="x in styles" :key="x.id" :label="x.styleNo+' · '+x.name" :value="x.id"/></el-select><el-select v-model="bomForm.colorId" placeholder="颜色"><el-option v-for="x in colors" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-select v-model="bomForm.sizeId" placeholder="尺码"><el-option v-for="x in sizes" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-select v-model="bomForm.materialId" placeholder="物料"><el-option v-for="x in materials" :key="x.id" :label="x.code+' · '+x.name" :value="x.id"/></el-select><el-input-number v-model="bomForm.qtyPerPiece" :min="0.000001" :precision="6" placeholder="单件用量"/><el-input-number v-model="bomForm.lossRate" :min="0" :max="1" :precision="4" placeholder="损耗率"/></template><template v-else-if="active==='工艺路线'"><el-select v-model="routeForm.styleId" placeholder="款号"><el-option v-for="x in styles" :key="x.id" :label="x.styleNo+' · '+x.name" :value="x.id"/></el-select><el-input-number v-model="routeForm.versionNo" :min="1" placeholder="新版本号"/><el-select v-model="routeForm.operationIds" multiple collapse-tags placeholder="按执行顺序选择工序"><el-option v-for="x in operations" :key="x.id" :label="x.name+' · '+x.pieceRate" :value="x.id"/></el-select></template><template v-else-if="active==='采购订单'"><el-input v-model="purchaseForm.poNo" placeholder="采购单号"/><el-select v-model="purchaseForm.supplierId" placeholder="供应商"><el-option v-for="x in suppliers" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-date-picker v-model="purchaseForm.dueDate" value-format="YYYY-MM-DD" placeholder="交期"/><el-select v-model="purchaseForm.materialId" placeholder="物料"><el-option v-for="x in materials" :key="x.id" :label="x.code+' · '+x.name" :value="x.id"/></el-select><el-input-number v-model="purchaseForm.orderedQty" :min="1" placeholder="采购量"/><el-input-number v-model="purchaseForm.unitCost" :min="0" :precision="4" placeholder="单价"/></template><template v-else-if="active==='生产工单'"><el-input v-model="productionForm.orderNo" placeholder="生产工单号"/><el-select v-model="productionForm.bomId" placeholder="已发布BOM"><el-option v-for="x in boms.filter(y => y.status === 'RELEASED')" :key="x.id" :label="x.styleNo+' · V'+x.version" :value="x.id"/></el-select><el-select v-model="productionForm.skuId" placeholder="SKU"><el-option v-for="x in skus" :key="x.id" :label="x.styleNo+' · '+x.color+' · '+x.size" :value="x.id"/></el-select><el-input-number v-model="productionForm.plannedQty" :min="1" placeholder="计划数量"/></template>
<template v-else-if="active==='原料收货'"><el-select v-model="receiveForm.materialId" placeholder="物料"><el-option v-for="x in materials" :key="x.id" :label="x.code+' · '+x.name" :value="x.id"/></el-select><el-select v-model="receiveForm.supplierId" placeholder="供应商"><el-option v-for="x in suppliers" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-input v-model="receiveForm.lotNo" placeholder="批次/匹码"/><el-input v-model="receiveForm.dyeLot" placeholder="缸号"/><el-select v-model="receiveForm.colorId" placeholder="颜色" clearable><el-option v-for="x in colors" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-input-number v-model="receiveForm.quantity" :min="0.001" :precision="3" placeholder="收货数量"/><el-input-number v-model="receiveForm.unitCost" :min="0" :precision="4" placeholder="单位成本"/></template>
<template v-else-if="active==='产能资源'">
  <el-select v-model="resourceForm.type"><el-option label="班组" value="TEAM"/><el-option label="机台" value="MACHINE"/></el-select>
  <el-input v-model="resourceForm.code" placeholder="编码"/>
  <el-input v-model="resourceForm.name" placeholder="名称"/>
  <el-input-number v-model="resourceForm.dailyCapacity" :min="1"/>
</template>
<template v-else-if="active==='补料审批'">
  <el-select v-model="extraForm.productionOrderId" placeholder="选择生产工单"><el-option v-for="order in orders" :key="order.id" :value="order.id" :label="order.orderNo"/></el-select>
  <el-select v-model="extraForm.materialId" placeholder="选择物料"><el-option v-for="material in materials" :key="material.id" :value="material.id" :label="material.name"/></el-select>
  <el-input-number v-model="extraForm.quantity" :min="0.001" :precision="3"/>
  <el-input v-model="extraForm.reason" placeholder="补料原因" maxlength="500"/>
</template>
<template v-else-if="active==='生产领料'"><el-select v-model="issueForm.productionOrderId" placeholder="生产工单"><el-option v-for="x in orders" :key="x.id" :label="x.orderNo" :value="x.id"/></el-select><el-select v-model="issueForm.materialId" placeholder="物料"><el-option v-for="x in materials" :key="x.id" :label="x.code+' · '+x.name" :value="x.id"/></el-select><el-select v-model="issueForm.lotId" placeholder="批次"><el-option v-for="x in lots.filter(y=>!issueForm.materialId||y.materialId===issueForm.materialId)" :key="x.id" :label="x.lotNo+' · 可用 '+x.availableQty" :value="x.id"/></el-select><el-input-number v-model="issueForm.quantity" :min="0.001" :precision="3" placeholder="领料数量"/></template>
<template v-else-if="active==='半成品交接'"><el-select v-model="handoffForm.productionLineId" placeholder="工单SKU明细"><el-option v-for="x in productionLines" :key="x.id" :label="x.orderNo+' · '+x.styleNo+' · '+x.color+' · '+x.size" :value="x.id"/></el-select><el-select v-model="handoffForm.fromOperationId" placeholder="移出工序"><el-option v-for="x in operations" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-select v-model="handoffForm.toOperationId" placeholder="接收工序"><el-option v-for="x in operations" :key="x.id" :label="x.name" :value="x.id"/></el-select><el-input-number v-model="handoffForm.quantity" :min="1" placeholder="交接数量"/><el-input v-model="handoffForm.barcode" placeholder="半成品条码"/></template>
<template v-else-if="active==='质量检验'"><el-select v-model="qcForm.productionLineId" placeholder="工单SKU明细"><el-option v-for="x in productionLines" :key="x.id" :label="x.orderNo+' · '+x.styleNo+' · '+x.color+' · '+x.size" :value="x.id"/></el-select><el-select v-model="qcForm.inspectionType" placeholder="检验类型"><el-option label="首件" value="FIRST"/><el-option label="巡检" value="PATROL"/><el-option label="终检" value="FINAL"/></el-select><el-input-number v-model="qcForm.inspectedQty" :min="1" placeholder="检验数量"/><el-input-number v-model="qcForm.passedQty" :min="0" placeholder="合格数量"/><el-input v-model="qcForm.defectCode" placeholder="不良代码"/></template>
<template v-else-if="active==='成品入库'"><el-select v-model="finishedForm.productionLineId" placeholder="工单SKU明细"><el-option v-for="x in productionLines" :key="x.id" :label="x.orderNo+' · '+x.styleNo+' · '+x.color+' · '+x.size" :value="x.id"/></el-select><el-select v-model="finishedForm.qualityInspectionId" placeholder="合格检验单"><el-option v-for="x in inspections.filter(y=>y.inspectionType==='FINAL' && y.result==='PASS' && y.productionLineId===finishedForm.productionLineId)" :key="x.id" :label="'检验#'+x.id+' · 合格 '+x.passedQty" :value="x.id"/></el-select><el-input v-model="finishedForm.batchCode" maxlength="64" placeholder="批次号，留空自动生成"/><el-input v-model="finishedForm.binCode" maxlength="32" placeholder="库位，留空使用默认库位"/><el-input-number v-model="finishedForm.quantity" :min="1" placeholder="入库数量"/><el-select v-model="finishedForm.skuId" placeholder="SKU"><el-option v-for="x in skus" :key="x.id" :label="x.styleNo+' · '+x.color+' · '+x.size" :value="x.id"/></el-select></template><template #footer><el-button @click="showCreate=false">取消</el-button><el-button type="primary" @click="createRecord">保存</el-button></template></el-dialog><el-dialog :model-value="!!scheduleForm" title="工单排产" @close="scheduleForm=null">
  <div v-if="scheduleForm">
    <el-select v-model="scheduleForm.teamId" placeholder="选择班组"><el-option v-for="r in productionResources.filter(x=>x.type==='TEAM')" :key="r.id" :label="r.name" :value="r.id"/></el-select>
    <el-select v-model="scheduleForm.machineId" placeholder="选择机台"><el-option v-for="r in productionResources.filter(x=>x.type==='MACHINE')" :key="r.id" :label="r.name" :value="r.id"/></el-select>
    <el-date-picker v-model="scheduleForm.start" value-format="YYYY-MM-DD" placeholder="计划开始"/>
    <el-date-picker v-model="scheduleForm.end" value-format="YYYY-MM-DD" placeholder="计划完成"/>
    <el-input-number v-model="scheduleForm.priority" :min="0" :max="127"/>
  </div>
  <template #footer><el-button type="primary" @click="saveSchedule">保存排产</el-button></template>
</el-dialog><el-dialog :model-value="!!reservationForm" title="预留成品批次" @close="reservationForm=null">
  <div v-if="reservationForm">
    <el-select v-model="reservationForm.orderId" placeholder="选择销售订单"><el-option v-for="o in salesOrders" :key="o.id" :value="o.id" :label="o.orderNo"/></el-select>
    <el-input-number v-model="reservationForm.quantity" :min="1"/>
  </div>
  <template #footer><el-button type="primary" @click="saveReservation">提交预留</el-button></template>
</el-dialog></section></main></template>
<style>
:root{font-family:"Microsoft YaHei UI","PingFang SC",system-ui,sans-serif;color:#172b36;background:#eef3f5;--el-color-primary:#086d62;--el-color-primary-light-3:#3b897f}
*{box-sizing:border-box}
body{margin:0;min-width:320px}
button:focus-visible,a:focus-visible{outline:3px solid #25a997;outline-offset:3px}
.erp-shell{display:grid;grid-template-columns:208px minmax(0,1fr);grid-template-rows:auto minmax(0,1fr);height:100dvh}
.erp-shell>header{grid-column:1/-1;display:flex;align-items:flex-start;justify-content:space-between;gap:16px;background:#fff;padding:20px 28px;border-bottom:1px solid #dbe5e9}
.erp-shell>header>div:first-child{min-width:0;flex:1}
.erp-shell>header>div:last-child{display:flex;flex-wrap:wrap;gap:8px}
.erp-shell>header .el-button+.el-button{margin-left:0}
h1{margin:0;font-size:24px;letter-spacing:.02em}
p{color:#526a75;margin:6px 0 0}
.erp-nav.el-menu{overflow:auto;padding:12px 10px;background:#152d39;border:0;--el-menu-text-color:#d4e4eb;--el-menu-active-color:#fff;--el-menu-hover-bg-color:#244653}
.erp-nav .el-menu-item{height:44px;margin:2px 0;border-radius:7px;font-size:14px}
.erp-nav .el-menu-item.is-active{background:#08766b;color:#fff;font-weight:700}
.erp-content{overflow:auto;min-width:0;padding:24px 28px}
.section-head{display:flex;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:14px}
.section-head h2{margin:0 auto 0 0;font-size:21px}
.section-head>div:has(button){display:flex;flex-wrap:wrap;gap:8px}
.section-head>div>button{margin-left:0!important}
.erp-content>.el-table{border:1px solid #dce7eb;border-radius:10px;--el-table-header-bg-color:#f1f7f8;--el-table-header-text-color:#284652;--el-table-row-hover-bg-color:#edf8f6}
.erp-content .el-table th.el-table__cell,.erp-content .el-table td.el-table__cell{padding:11px 0}
.kpis{margin-top:16px!important;display:grid!important;grid-template-columns:repeat(6,minmax(100px,1fr));gap:8px}
.kpis>.el-col{max-width:none;padding:9px 12px!important;background:#f0f7f6;border-radius:7px}
.kpis .el-statistic__head{color:#42626a}
.kpis .el-statistic__content{color:#075e55;font-variant-numeric:tabular-nums}
.login{width:min(440px,calc(100% - 32px));margin:clamp(32px,14vh,140px) auto;padding:32px;background:white;border:1px solid #d8e6e9;border-top:4px solid #08766b;border-radius:14px;box-shadow:0 20px 56px #14333f1a;display:grid;gap:14px}
.login p{margin:0}
.login>.el-button{min-height:44px}
.login .el-input{--el-input-height:44px}
.el-dialog{max-width:calc(100vw - 24px);border-radius:12px}
.el-dialog__body{display:grid;gap:12px}
.el-dialog__body>.el-select,.el-dialog__body>.el-input{width:100%}
@media(max-width:960px){.erp-shell{grid-template-columns:148px minmax(0,1fr)}.erp-content{padding:16px}.kpis{grid-template-columns:repeat(3,minmax(90px,1fr))}}
@media(max-width:640px){.erp-shell{grid-template-columns:112px minmax(0,1fr)}.erp-shell>header{padding:12px;flex-wrap:wrap}.erp-shell>header>div:first-child{flex-basis:100%}.erp-nav.el-menu{padding:6px}.erp-nav .el-menu-item{padding:0 8px!important}.erp-content{padding:12px}.kpis{grid-template-columns:repeat(2,minmax(0,1fr))}}
.mobile-nav{display:none}
@media(max-width:700px){
  .erp-shell{display:block;height:auto;min-height:100dvh}
  .erp-shell>header{padding:14px 16px;align-items:center}
  .erp-shell>header>div:first-child{flex-basis:auto}
  .erp-shell>header h1{font-size:19px}
  .erp-shell>header p{font-size:13px}
  .erp-shell>header>div:last-child{justify-content:flex-end}
  .erp-shell>header .el-button{min-height:40px}
  .erp-nav.el-menu{display:none}
  .mobile-nav{display:flex;align-items:center;gap:12px;padding:8px 16px;position:sticky;top:0;z-index:10;background:#152d39;color:white}
  .mobile-nav label{white-space:nowrap;font-size:14px}
  .mobile-nav select{min-width:0;flex:1;min-height:44px;padding:0 10px;color:#173843;background:#fff;border:1px solid #cbdadf;border-radius:8px;font:inherit}
  .erp-content{overflow:visible;padding:14px 12px 24px}
  .erp-content>.el-table{width:100%;max-width:100%}
  .erp-content .el-table__body-wrapper{overflow-x:auto}
  .section-head h2{font-size:18px}
  .section-head .el-button,.el-dialog__footer .el-button{min-height:42px}
  .el-dialog{width:calc(100vw - 24px)!important;margin-top:5vh!important;max-height:90dvh;overflow:auto}
  .el-dialog .el-input,.el-dialog .el-select,.el-dialog .el-date-editor,.el-dialog .el-input-number{max-width:100%}
}
</style>