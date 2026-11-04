<template>
  <div class="mx-auto w-full px-3 py-2">
    <div class="grid grid-cols-1 lg:grid-cols-12 gap-3 items-start">
      <section class="lg:col-span-9 rounded-lg border border-slate-200 bg-white shadow-sm overflow-hidden">

        <div class="border-b border-slate-200 bg-slate-50 px-4 py-2.5 flex items-center justify-between">
          <div>
            <span class="text-[10px] font-black uppercase tracking-wider text-sky-600 block leading-tight">{{ t('productionEntry.eyebrow') }}</span>
            <h2 class="text-lg font-black text-slate-900 leading-tight">{{ t('productionEntry.pageTitle') }}</h2>
          </div>
          <div class="rounded bg-amber-100 px-2.5 py-1 text-xs font-bold text-amber-800 border border-amber-300">
            {{ t('productionEntry.touchMode') }}
          </div>
        </div>
        <el-form ref="formRef" :model="form" :rules="formRules" label-position="top" class="p-3 space-y-2.5">

          <div class="grid grid-cols-2 md:grid-cols-3 gap-2.5 " >
            <el-form-item prop="reportDate" :label="t('productionEntry.reportDate')":show-message="false" class="!mb-0 ">
              <el-date-picker v-model="form.reportDate" type="date" value-format="YYYY-MM-DD" class="w-full el-form-item__content" size="default"/>
            </el-form-item>
            <el-form-item prop="lineCode" :label="t('productionEntry.line')":show-message="false" class="!mb-0">
              <el-select v-model="form.lineCode" size="default" class="w-full" :placeholder="t('productionEntry.selectLine')" @change="onLineChange">
                <el-option v-for="l in lines" :key="l.lineCode" :label="`${l.lineCode}`" :value="l.lineCode" />
              </el-select>
            </el-form-item>
            <el-form-item prop="machineCode" :label="t('productionEntry.machine')":show-message="false" class="!mb-0">
              <el-select v-model="form.machineCode" size="default" class="w-full" :placeholder="t('productionEntry.selectMachine')">
                <el-option v-for="m in filteredMachines" :key="m.machineCode" :label="`${m.machineCode} - ${m.description}`" :value="m.machineCode" />
              </el-select>
            </el-form-item>
          </div>
          <div class="grid grid-cols-2 md:grid-cols-4 gap-2.5">
            <el-form-item prop="shiftName" :label="t('productionEntry.shift')":show-message="false" class="!mb-0">
              <el-select v-model="form.shiftName" size="default" class="w-full" :placeholder="t('productionEntry.selectShift')">
                <el-option v-for="s in shifts" :key="s.shiftName" :label="s.shiftName" :value="s.shiftName" />
              </el-select>
            </el-form-item>
             <el-form-item :label="t('productionEntry.company')" class="!mb-0">
              <el-input v-model="form.company" size="default" readonly :placeholder="t('productionEntry.enterCompany')" />
            </el-form-item>
            <el-form-item prop="responsibleLeader" :label="t('productionEntry.responsibleLeader')":show-message="false" class="!mb-0">
              <el-select
                ref="leaderSelectRef"
                v-model="form.responsibleLeader"
                size="default"
                class="w-full"
                data-no-global-keyboard="true"
                :placeholder="selectKeypadPlaceholder('leader', null, t('productionEntry.enterResponsibleLeader'))"
                clearable
                filterable
                :filter-method="noopSelectFilter"
                @change="onLeaderSelectChange"
                @focus="openTextKeypad('leader')"
                @click="openTextKeypad('leader')"
              >
                <el-option
                  v-for="leader in filteredLeaderOptions"
                  :key="leader.username"
                  :label="leader.label"
                  :value="leader.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item prop="employmentStatus" :label="t('productionEntry.employmentStatus')" :show-message="false" class="!mb-0">
              <el-select v-model="form.employmentStatus" size="default" class="w-full">
                <el-option :label="t('productionEntry.employmentStatuses.normal')" value="NORMAL" />
                <el-option :label="t('productionEntry.employmentStatuses.trainee')" value="TRAINEE" />
              </el-select>
            </el-form-item>
          </div>
          <div class="grid grid-cols-2 md:grid-cols-4 gap-2.5">
            <el-form-item :label="t('productionEntry.shiftTime')" class="!mb-0">
              <el-input 
                :model-value="formatNumber(selectedShiftMinutes, 0)" 
                size="default" 
                readonly 
                class="font-bold text-sky-700" 
              />
            </el-form-item>

            <el-form-item :label="t('productionEntry.dailyTargetDay')" class="!mb-0">
              <el-input
                :model-value="formatFloorNumber(dailyTargetDayPreview)"
                size="default"
                readonly
                class="font-bold text-indigo-700"
              />
            </el-form-item>

            <el-form-item :label="t('productionEntry.actualTarget')" class="!mb-0">
              <el-input 
                :model-value="formatFloorNumber(dailyTargetPreview)" 
                size="default" 
                readonly 
                class="font-bold text-indigo-700" 
              />
            </el-form-item>

            <el-form-item :label="t('productionEntry.actualMinutes')" class="!mb-0">
              <el-input 
                :model-value="formatNumber(actualOperatingMinutes, 0)" 
                size="default" 
                readonly 
                class="font-bold text-emerald-700" 
              />
            </el-form-item>
          </div>   
          <div class="rounded-lg border border-slate-200 bg-slate-50 p-2.5">
            <div class="grid grid-cols-1 md:grid-cols-12 gap-2.5 items-end">
              <el-form-item prop="partNumber" :label="t('productionEntry.partNumber')" :show-message="false" class="!mb-0 md:col-span-6">
                <el-select
                  ref="productSelectRef"
                  v-model="form.partNumber"
                  size="default"
                  class="w-full"
                  data-no-global-keyboard="true"
                  filterable
                  :filter-method="noopSelectFilter"
                  :placeholder="selectKeypadPlaceholder('product', null, t('productionEntry.scanBarcode'))"
                  @change="onProductSelectChange"
                  @focus="openTextKeypad('product')"
                  @click="openTextKeypad('product')"
                >
                  <el-option v-for="p in filteredProductOptions" :key="p.partNumber" :label="p.partNumber" :value="p.partNumber">
                    <span class="font-bold">{{ p.partNumber }}</span>
                    <span class="ml-2 text-xs text-slate-400">{{ p.partName }}</span>
                  </el-option>
                </el-select>
              </el-form-item>
              <el-form-item :label="t('productionEntry.partName')" class="!mb-0 md:col-span-6">
                <el-input v-model="form.partName" size="default" readonly placeholder="-" />
              </el-form-item>
              <el-form-item prop="processId" :label="t('productionEntry.processes')":show-message="false" class="!mb-0 md:col-span-6">
                <el-select
                  ref="processSelectRef"
                  v-model="form.processId"
                  filterable
                  clearable
                  size="default"
                  class="w-full"
                  data-no-global-keyboard="true"
                  :placeholder="selectKeypadPlaceholder('process', null, t('productionEntry.selectProcesses'))"
                  :filter-method="noopSelectFilter"
                  @change="onProcessSelectChange"
                  @focus="openTextKeypad('process')"
                  @click="openTextKeypad('process')"
                >
                  <el-option
                    v-for="process in filteredProcessOptions"
                    :key="process.id"
                    :label="formatProcessOption(process)"
                    :value="process.id"
                  />
                </el-select>
              </el-form-item>
              <el-form-item :label="t('productionEntry.cycleTime')" class="!mb-0 md:col-span-6">
                <el-input v-model="form.cycleTime" size="default" readonly placeholder="-" />
              </el-form-item>
            </div>
          </div>    
          <div class="grid grid-cols-2 md:grid-cols-2 gap-2.5">
            <div class="mt-2.5 grid grid-cols-2 md:grid-cols-3 gap-2.5 ">
              <el-form-item prop="inputQuantity" :label="t('productionEntry.inputQuantity')":show-message="false" :v-slot="{ error }" class=" !mb-0" required>
                <div class="el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementQuantity('inputQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number
                    v-model="form.inputQuantity"
                    :min="0"
                    :max="999999"
                    size="default"
                    class="min-w-0 flex-1 quantity-stepper-input"
                    data-no-global-keyboard="true"
                    :controls="false"
                    @focus="handleQuantityFocus('inputQuantity', $event)"
                    @click="openQuantityKeypad('inputQuantity')"
                    @update:model-value="syncQuantityKeypad('inputQuantity', $event)"
                  />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementQuantity('inputQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>

              <el-form-item :label="t('productionEntry.goodQuantity')" class=" !mb-0">
                <el-input :model-value="formatNumber(baseGoodQuantity, 0)" size="default" readonly class="font-bold text-emerald-700" />
              </el-form-item>

              <el-form-item :label="t('productionEntry.internalDefectQuantity')" class=" !mb-0">
                <div class=" el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementQuantity('internalDefectQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number
                    v-model="form.internalDefectQuantity"
                    :min="0"
                    :max="form.inputQuantity || 999999"
                    size="default"
                    class="min-w-0 flex-1 quantity-stepper-input"
                    data-no-global-keyboard="true"
                    :controls="false"
                    @focus="handleQuantityFocus('internalDefectQuantity', $event)"
                    @click="openQuantityKeypad('internalDefectQuantity')"
                    @update:model-value="syncQuantityKeypad('internalDefectQuantity', $event)"
                  />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementQuantity('internalDefectQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
            </div>
            <div class="mt-2.5 grid grid-cols-2 md:grid-cols-3 gap-2.5 ">
              <el-form-item :label="t('productionEntry.externalDefectQuantity')" class="col-span-1 !mb-0">
                <div class="el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementQuantity('externalDefectQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number
                    v-model="form.externalDefectQuantity"
                    :min="0"
                    :max="form.inputQuantity || 999999"
                    size="default"
                    class="min-w-0 flex-1 quantity-stepper-input"
                    data-no-global-keyboard="true"
                    :controls="false"
                    @focus="handleQuantityFocus('externalDefectQuantity', $event)"
                    @click="openQuantityKeypad('externalDefectQuantity')"
                    @update:model-value="syncQuantityKeypad('externalDefectQuantity', $event)"
                  />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementQuantity('externalDefectQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
              <el-form-item :label="t('productionEntry.lotNo')" class=" col-span-2 !mb-0">
              <div class="flex w-full gap-1.5">
                <el-input v-model="form.lotNo" size="default" class="min-w-0 flex-1" :placeholder="t('productionEntry.enterLotNo')" />
                <el-button type="primary" size="default" class="action-icon-button" @click="addLotRow()">
                  <Plus class="h-4 w-4" />
                </el-button>
              </div>
              </el-form-item>
            </div>
          </div>
          <div class="mt-2.5 grid grid-cols-1 md:grid-cols-3 gap-2.5">
            <template v-for="(item, index) in form.downtimeItems" :key="index">
              <el-form-item class="!mb-0">
                <el-select
                  :ref="el => setDowntimeCategorySelectRef(el, index)"
                  v-model="item.reasonCategoryCode"
                  size="default"
                  class="w-full"
                  data-no-global-keyboard="true"
                  :placeholder="selectKeypadPlaceholder('downtimeCategory', index, t('productionEntry.downtimeCategory'))"
                  clearable
                  filterable
                  :filter-method="noopSelectFilter"
                  @change="onDowntimeCategorySelectChange(index)"
                  @focus="openTextKeypad('downtimeCategory', index)"
                  @click="openTextKeypad('downtimeCategory', index)"
                >
                  <el-option v-for="category in filteredDowntimeCategoryOptions(index)" :key="category.reasonCategoryCode" :label="category.label" :value="category.reasonCategoryCode" />
                </el-select>
              </el-form-item>
              <el-form-item class="!mb-0">
                <el-select
                  :ref="el => setDowntimeReasonSelectRef(el, index)"
                  v-model="item.reason"
                  size="default"
                  class="w-full"
                  data-no-global-keyboard="true"
                  :placeholder="selectKeypadPlaceholder('downtimeReason', index, t('productionEntry.downtimeReason'))"
                  filterable
                  :filter-method="noopSelectFilter"
                  @change="onDowntimeReasonSelectChange(index)"
                  @focus="openTextKeypad('downtimeReason', index)"
                  @click="openTextKeypad('downtimeReason', index)"
                >
                  <el-option v-for="r in filteredDowntimeReasonOptions(index)" :key="r.value" :label="r.label" :value="r.value" />
                </el-select>
              </el-form-item>
              <el-form-item class="!mb-0">
                <div class="el-form-item__content flex gap-1.5">
                  <div class="flex min-w-0 flex-1 overflow-hidden rounded border border-slate-300 bg-white">
                    <el-button
                      size="default"
                      class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                      @click="decrementDowntimeMinutes(index)"
                    >
                      <Minus class="h-4 w-4" />
                    </el-button>
                    <el-input-number
                      v-model="item.minutes"
                      :min="0"
                      :max="1440"
                      size="default"
                      class="min-w-0 flex-1 downtime-minutes-input !mb-0"
                      data-no-global-keyboard="true"
                      :controls="false"
                      @focus="handleDowntimeFocus(index, $event)"
                      @click="openDowntimeKeypad(index)"
                      @update:model-value="syncDowntimeKeypad(index, $event)"
                    />
                    <el-button
                      size="default"
                      class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                      @click="incrementDowntimeMinutes(index)"
                    >
                      <Plus class="h-4 w-4" />
                    </el-button>
                  </div>
                  <el-button
                    v-if="index === 0"
                    type="primary"
                    size="default"
                    class="action-icon-button"
                    @click="addDowntimeItem(index)"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                  <el-button
                    v-if="index > 0"
                    type="danger"
                    plain
                    size="default"
                    class="action-icon-button"
                    @click="removeDowntimeItem(index)"
                  >
                    <Trash2 class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
            </template>
          </div>
          <div v-for="(item, index) in form.lotRows" :key="index" class="grid grid-cols-2 md:grid-cols-2 gap-2.5">
            <div class="grid grid-cols-2 md:grid-cols-3 gap-2.5 ">
              <el-form-item class=" !mb-0">
                <div class="el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementLotQuantity(item, 'inputQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number v-model="item.inputQuantity" :min="0" :max="999999" size="default" class="min-w-0 flex-1 quantity-stepper-input" :controls="false" />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementLotQuantity(item, 'inputQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
              <el-form-item class=" !mb-0">
                <el-input :model-value="formatNumber(lotRowGoodQuantity(item), 0)" size="default" readonly class="font-bold text-emerald-700" />
              </el-form-item>
              <el-form-item class=" !mb-0">
                <div class="el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementLotQuantity(item, 'internalDefectQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number v-model="item.internalDefectQuantity" :min="0" :max="item.inputQuantity || 999999" size="default" class="min-w-0 flex-1 quantity-stepper-input" :controls="false" />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementLotQuantity(item, 'internalDefectQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
            </div>
            <div class="grid grid-cols-2 md:grid-cols-3 gap-2.5 ">
              <el-form-item class="col-span-1 !mb-0">
                <div class="el-form-item__content flex min-w-0 overflow-hidden rounded border border-slate-300 bg-white">
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                    @click="decrementLotQuantity(item, 'externalDefectQuantity')"
                  >
                    <Minus class="h-4 w-4" />
                  </el-button>
                  <el-input-number v-model="item.externalDefectQuantity" :min="0" :max="item.inputQuantity || 999999" size="default" class="min-w-0 flex-1 quantity-stepper-input" :controls="false" />
                  <el-button
                    size="default"
                    class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                    @click="incrementLotQuantity(item, 'externalDefectQuantity')"
                  >
                    <Plus class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
              <el-form-item class="col-span-2 !mb-0">
                <div class="flex w-full gap-1.5">
                  <el-input v-model="item.lotNo" size="default" class="min-w-0 flex-1" :placeholder="t('productionEntry.enterLotNo')" />
                  <el-button type="danger" plain size="default" class="action-icon-button" @click="removeLotRow(index)">
                    <Trash2 class="h-4 w-4" />
                  </el-button>
                </div>
              </el-form-item>
            </div>
            <template v-for="(downtime, downtimeIndex) in item.downtimeItems" :key="downtimeIndex">
              <div class="col-span-2 grid grid-cols-1 md:grid-cols-3 gap-2.5">
                <el-form-item class="!mb-0">
                  <el-select
                    :ref="el => setDowntimeCategorySelectRef(el, lotDowntimeKey(index, downtimeIndex))"
                    v-model="downtime.reasonCategoryCode"
                    size="default"
                    class="w-full"
                    data-no-global-keyboard="true"
                    :placeholder="selectKeypadPlaceholder('downtimeCategory', lotDowntimeKey(index, downtimeIndex), t('productionEntry.downtimeCategory'))"
                    clearable
                    filterable
                    :filter-method="noopSelectFilter"
                    @change="onDowntimeCategorySelectChange(lotDowntimeKey(index, downtimeIndex))"
                    @focus="openTextKeypad('downtimeCategory', lotDowntimeKey(index, downtimeIndex))"
                    @click="openTextKeypad('downtimeCategory', lotDowntimeKey(index, downtimeIndex))"
                  >
                    <el-option v-for="category in filteredDowntimeCategoryOptions(lotDowntimeKey(index, downtimeIndex))" :key="category.reasonCategoryCode" :label="category.label" :value="category.reasonCategoryCode" />
                  </el-select>
                </el-form-item>
                <el-form-item class="!mb-0">
                  <el-select
                    :ref="el => setDowntimeReasonSelectRef(el, lotDowntimeKey(index, downtimeIndex))"
                    v-model="downtime.reason"
                    size="default"
                    class="w-full"
                    data-no-global-keyboard="true"
                    :placeholder="selectKeypadPlaceholder('downtimeReason', lotDowntimeKey(index, downtimeIndex), t('productionEntry.downtimeReason'))"
                    filterable
                    :filter-method="noopSelectFilter"
                    @change="onDowntimeReasonSelectChange(lotDowntimeKey(index, downtimeIndex))"
                    @focus="openTextKeypad('downtimeReason', lotDowntimeKey(index, downtimeIndex))"
                    @click="openTextKeypad('downtimeReason', lotDowntimeKey(index, downtimeIndex))"
                  >
                    <el-option v-for="r in filteredDowntimeReasonOptions(lotDowntimeKey(index, downtimeIndex))" :key="r.value" :label="r.label" :value="r.value" />
                  </el-select>
                </el-form-item>
                <el-form-item class="!mb-0">
                  <div class="el-form-item__content flex gap-1.5">
                    <div class="flex min-w-0 flex-1 overflow-hidden rounded border border-slate-300 bg-white">
                      <el-button
                        size="default"
                        class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-r !border-slate-300 !bg-slate-50 !p-0"
                        @click="decrementDowntimeMinutes(lotDowntimeKey(index, downtimeIndex))"
                      >
                        <Minus class="h-4 w-4" />
                      </el-button>
                      <el-input-number
                        v-model="downtime.minutes"
                        :min="0"
                        :max="1440"
                        size="default"
                        class="min-w-0 flex-1 downtime-minutes-input !mb-0"
                        data-no-global-keyboard="true"
                        :controls="false"
                        @focus="handleDowntimeFocus(lotDowntimeKey(index, downtimeIndex), $event)"
                        @click="openDowntimeKeypad(lotDowntimeKey(index, downtimeIndex))"
                        @update:model-value="syncDowntimeKeypad(lotDowntimeKey(index, downtimeIndex), $event)"
                      />
                      <el-button
                        size="default"
                        class="!h-[2.125rem] !w-10 !rounded-none !border-0 !border-l !border-slate-300 !bg-slate-50 !p-0"
                        @click="incrementDowntimeMinutes(lotDowntimeKey(index, downtimeIndex))"
                      >
                        <Plus class="h-4 w-4" />
                      </el-button>
                    </div>
                    <el-button
                      v-if="downtimeIndex === 0"
                      type="primary"
                      size="default"
                      class="action-icon-button"
                      @click="addDowntimeItem(lotDowntimeKey(index, downtimeIndex))"
                    >
                      <Plus class="h-4 w-4" />
                    </el-button>
                    <el-button
                      v-if="downtimeIndex > 0"
                      type="danger"
                      plain
                      size="default"
                      class="action-icon-button"
                      @click="removeDowntimeItem(lotDowntimeKey(index, downtimeIndex))"
                    >
                      <Trash2 class="h-4 w-4" />
                    </el-button>
                  </div>
                </el-form-item>
              </div>
            </template>
          </div>
            <div class="pt-2 flex flex-wrap items-center gap-3">
              <el-button type="primary" size="large" class="flex-1 !h-10 text-base font-bold" :loading="saving" @click="saveReport">
                <Save class="mr-2 h-4 w-4" />
                {{ t('productionEntry.save') }}
              </el-button>
              <el-button type="danger" size="large" class="!h-10 text-base" :disabled="selectedReports.length === 0" @click="deleteSelectedReports">
                {{ t('productionEntry.deleteSelected') }}
              </el-button>
              <el-button type="info" size="large" class="!h-10 text-base" @click="searchMyReports">
                {{ t('productionEntry.search') }}
              </el-button>
            <el-button size="large" class="!h-10 text-base" @click="resetForm">
              <RotateCcw class="mr-2 h-4 w-4" />
              {{ t('productionEntry.reset') }}
            </el-button>
          </div>

          <div class="mt-4 rounded-lg border border-slate-200 bg-slate-50 p-4">
            <div class="mb-3 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h3 class="text-sm font-black text-slate-900">{{ t('productionEntry.myReportsTitle') }}</h3>
              </div>
              <div class="flex items-center gap-2 md:col-span-2">
                <el-select v-if="session?.username !== 'operator01'" v-model="operatorFilter" clearable size="small" class="!w-48" :placeholder="t('productionEntry.filterOperator')">
                  <el-option v-for="operator in reportOperators" :key="operator" :label="operator" :value="operator" />
                </el-select>
                <el-popover placement="bottom-end" :width="240" trigger="click">
                  <template #reference>
                    <el-button class="!m-0 px-2.5" title="Tùy chỉnh cột">
                      <el-icon class="mr-1"><Operation /></el-icon>
                    </el-button>
                  </template>
                  <div class="column-setting-popover">
                    <div class="font-bold border-b pb-1.5 mb-2 flex justify-between items-center text-sm text-slate-700">
                      <span>{{ t('reports.selectColumns') }}</span>
                      <el-checkbox
                        v-model="checkAll"
                        :indeterminate="isIndeterminate"
                        @change="handleCheckAllChange"
                      >
                        {{ 'ALL' }}
                      </el-checkbox>
                    </div>
                    <div class="max-h-60 overflow-y-auto flex flex-col gap-1.5">
                      <el-checkbox
                        v-for="col in allColumns"
                        :key="col.key"
                        v-model="columnVisibility[col.key]"
                        @change="handleColumnChange"
                      >
                        {{ col.label }}
                      </el-checkbox>
                    </div>
                  </div>
                </el-popover>
                <el-button class="!m-0 px-2.5" link type="primary" size="small" @click="loadMyReports">{{ t('productionEntry.refresh') }}</el-button>
              </div>
            </div>
            <div class="my-reports-excel-wrap" v-loading="myReportsLoading">
              <table class="my-reports-excel-table">
                <thead>
                  <tr>
                    <th class="select-col"></th>
                    <th>{{ t('productionEntry.confirmation.title') }}</th>
                    <th v-if="isColVisible('reportDate')">{{ t('productionEntry.table.reportDate') }}</th>
                    <th v-if="isColVisible('lineCode')">{{ t('productionEntry.table.lineCode') }}</th>
                    <th v-if="isColVisible('shiftName')" class="reason-col2">{{ t('productionEntry.table.shiftName') }}</th>
                    <th v-if="isColVisible('machineCode')">{{ t('productionEntry.table.machineCode') }}</th>
                    <th v-if="isColVisible('partNumber')">{{ t('productionEntry.table.partNumber') }}</th>
                    <th v-if="isColVisible('partName')">{{ t('productionEntry.table.partName') }}</th>
                    <th v-if="isColVisible('processIds')">{{ t('productionEntry.table.processIds') }}</th>
                    <th v-if="isColVisible('company')">{{ t('productionEntry.table.company') }}</th>
                    <th v-if="isColVisible('operatorName')">{{ t('productionEntry.table.operatorName') }}</th>
                    <th v-if="isColVisible('employmentStatus')">{{ t('productionEntry.table.employmentStatus') }}</th>
                    <th v-if="isColVisible('responsibleLeader')">{{ t('productionEntry.table.responsibleLeader') }}</th>
                    <th v-if="isColVisible('downtimeReason')" class="reason-col">{{ t('productionEntry.table.downtimeReason') }}</th>
                    <th v-if="isColVisible('downtimeTime')">{{ t('productionEntry.table.downtimeTime') }}</th>
                    <th v-if="isColVisible('responsibility')">{{ t('productionEntry.table.responsibility') }}</th>
                    <th v-if="isColVisible('deductionPercent')">{{ t('productionEntry.table.deductionPercent') }}</th>
                    <th v-if="isColVisible('totalOperatingMinutes')">{{ t('productionEntry.table.totalOperatingMinutes') }}</th>
                    <th v-if="isColVisible('downtimeMinutes')">{{ t('productionEntry.table.downtimeMinutes') }}</th>
                    <th v-if="isColVisible('inputGoodDefect')">{{ t('productionEntry.table.inputGoodDefect') }}</th>
                    <th v-if="isColVisible('internalDefectQuantity')">{{ t('productionEntry.table.internalDefectQuantity') }}</th>
                    <th v-if="isColVisible('externalDefectQuantity')">{{ t('productionEntry.table.externalDefectQuantity') }}</th>
                    <th v-if="isColVisible('lotNo')">{{ t('productionEntry.table.lotNo') }}</th>
                    <th v-if="isColVisible('shiftStandardTimeMinutes')">{{ t('productionEntry.table.shiftStandardTimeMinutes') }}</th>
                    <th v-if="isColVisible('dailyTargetDayQuantity')">{{ t('productionEntry.table.dailyTargetDayQuantity') }}</th>
                    <th v-if="isColVisible('dailyTargetQuantity')">{{ t('productionEntry.table.dailyTargetQuantity') }}</th>
                    <th v-if="isColVisible('productionEfficiency')">{{ t('productionEntry.table.productionEfficiency') }}</th>
                    <th v-if="isColVisible('dailyTargetEfficiency')">{{ t('productionEntry.table.dailyTargetEfficiency') }}</th>
                    <th v-if="isColVisible('availabilityRate')">{{ t('productionEntry.table.availabilityRate') }}</th>
                    <th v-if="isColVisible('performanceRate')">{{ t('productionEntry.table.performanceRate') }}</th>
                    <th v-if="isColVisible('qualityRate')" class="reason-col1">{{ t('productionEntry.table.qualityRate') }}</th>
                    <th v-if="isColVisible('oee')">{{ t('productionEntry.table.oee') }}</th>
                    <th v-if="isColVisible('evaluationLabel')" class="reason-col2">{{ t('productionEntry.table.evaluationLabel') }}</th>            
                  </tr>
                </thead>
                <tbody>
                  <tr v-if="!myReportRows.length">
                    <td class="empty-cell" :colspan="currentVisibleColCount">-</td>
                  </tr>
                  <template v-for="line in myReportRows" :key="line.key">
                    <tr :class="{ 'selected-row': isReportSelectedForTable(line.report.id), 'locked-row': !canModifyReport(line.report) }" @click="handleRowClick(line.report)">
                      <td v-if="line.showReport" :rowspan="line.reportRowspan" class="center-cell">
                        <input
                          type="checkbox"
                          :checked="isReportSelectedForTable(line.report.id)"
                          :disabled="!canModifyReport(line.report)"
                          @click.stop
                          @change="toggleMyReportSelection(line.report, $event.target.checked)"
                        />
                      </td>
                      <td v-if="line.showReport" :rowspan="line.reportRowspan" class="center-cell" @click.stop>
                        <ReportConfirmationStatus v-if="line.report.confirmedAt" :report="line.report" />
                        <el-button v-else-if="canConfirmReport(line.report)" type="success" size="small" :loading="confirmingReportId === line.report.id" :disabled="confirmingReportId !== null" @click="confirmReport(line.report)">
                          <Check class="mr-1 h-4 w-4" />{{ t('productionEntry.confirmation.confirm') }}
                        </el-button>
                        <ReportConfirmationStatus v-else :report="line.report" />
                      </td>
                      <td v-if="line.showReport && isColVisible('reportDate')" :rowspan="line.reportRowspan" class="center-cell">{{ line.report.reportDate }}</td>
                      <td v-if="line.showReport && isColVisible('lineCode')" :rowspan="line.reportRowspan" class="center-cell">{{ line.report.lineCode }}</td>
                      <td v-if="line.showReport && isColVisible('shiftName')" :rowspan="line.reportRowspan">{{ line.report.shiftName }}</td>
                      <td v-if="line.showReport && isColVisible('machineCode')" :rowspan="line.reportRowspan" class="center-cell">{{ line.report.machineCode }}</td>
                      <td v-if="line.showReport && isColVisible('partNumber')" :rowspan="line.reportRowspan">{{ line.report.partNumber }}</td>
                      <td v-if="line.showReport && isColVisible('partName')" :rowspan="line.reportRowspan" class="text-cell">{{ line.report.partName }}</td>
                      <td v-if="line.showReport && isColVisible('processIds')" :rowspan="line.reportRowspan" class="text-cell">{{ formatProcessIds(line.report.processIds) }}</td>
                      <td v-if="line.showReport && isColVisible('company')" :rowspan="line.reportRowspan">{{ line.report.company }}</td>
                      <td v-if="line.showReport && isColVisible('operatorName')" :rowspan="line.reportRowspan">{{ line.report.operatorName || line.report.createdBy || '-' }}</td>
                      <td v-if="line.showReport && isColVisible('employmentStatus')" :rowspan="line.reportRowspan">{{ employmentStatusLabel(line.report.employmentStatus) }}</td>
                      <td v-if="line.showReport && isColVisible('responsibleLeader')" :rowspan="line.reportRowspan">{{ line.report.responsibleLeader || '-' }}</td>

                      
                      <!-- Nhóm Thời gian dừng máy (Không có rowspan) -->
                      <td v-if="isColVisible('downtimeReason')" class="text-cell reason-col">{{ line.downtime.reason }}</td>
                      <td v-if="isColVisible('downtimeTime')" class="number-cell">{{ line.downtime.minutes }}</td>
                      
                      <!-- Nhóm Chỉ số thời gian bồi thường / Khấu trừ -->
                      <td v-if="line.showReport && isColVisible('responsibility')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.responsibility) }}</td>
                      <td v-if="line.showReport && isColVisible('deductionPercent')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.deductionPercent) }}</td>
                      <td v-if="line.showReport && isColVisible('totalOperatingMinutes')" :rowspan="line.reportRowspan" class="number-cell">{{ line.report.totalOperatingMinutes }}</td>
                      <td v-if="line.showReport && isColVisible('downtimeMinutes')" :rowspan="line.reportRowspan" class="number-cell">{{ line.report.downtimeMinutes }}</td>
                      
                      <!-- Nhóm Lô hàng (Trường hợp CÓ Lot) -->
                      <td v-if="line.showLot && isColVisible('inputGoodDefect')" :rowspan="line.lotRowspan" class="center-cell">{{ line.lot.inputGoodDefect }}</td>
                      <td v-if="line.showLot && isColVisible('internalDefectQuantity')" :rowspan="line.lotRowspan" class="number-cell">{{ line.lot.internalDefectQuantity }}</td>
                      <td v-if="line.showLot && isColVisible('externalDefectQuantity')" :rowspan="line.lotRowspan" class="number-cell">{{ line.lot.externalDefectQuantity }}</td>
                      <td v-if="line.showLot && isColVisible('lotNo')" :rowspan="line.lotRowspan" class="center-cell">{{ line.lot.lotNo }}</td>
                      
                      <!-- Nhóm Lô hàng (Trường hợp KHÔNG CÓ Lot) -->
                      <td v-if="!line.lot && isColVisible('inputGoodDefect')" class="center-cell">-</td>
                      <td v-if="!line.lot && isColVisible('internalDefectQuantity')" class="number-cell">-</td>
                      <td v-if="!line.lot && isColVisible('externalDefectQuantity')" class="number-cell">-</td>
                      <td v-if="!line.lot && isColVisible('lotNo')" class="center-cell">-</td>
                      
                      <!-- Nhóm Sản lượng & Hiệu suất OEE -->
                      <td v-if="line.showReport && isColVisible('shiftStandardTimeMinutes')" :rowspan="line.reportRowspan" class="number-cell">{{ line.report.shiftStandardTimeMinutes }}</td>
                      <td v-if="line.showReport && isColVisible('dailyTargetDayQuantity')" :rowspan="line.reportRowspan" class="number-cell">{{ formatFloorNumber(line.report.dailyTargetDayQuantity) }}</td>
                      <td v-if="line.showReport && isColVisible('dailyTargetQuantity')" :rowspan="line.reportRowspan" class="number-cell">{{ formatFloorNumber(line.report.dailyTargetQuantity) }}</td>
                      <td v-if="line.showReport && isColVisible('productionEfficiency')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.productionEfficiency) }}</td>
                      <td v-if="line.showReport && isColVisible('dailyTargetEfficiency')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.dailyTargetEfficiency) }}</td>
                      <td v-if="line.showReport && isColVisible('availabilityRate')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.availabilityRate) }}</td>
                      <td v-if="line.showReport && isColVisible('performanceRate')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.performanceRate) }}</td>
                      <td v-if="line.showReport && isColVisible('qualityRate')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.qualityRate) }}</td>
                      <td v-if="line.showReport && isColVisible('oee')" :rowspan="line.reportRowspan" class="number-cell">{{ formatPercent(line.report.oee) }}</td>
                      <td v-if="line.showReport && isColVisible('evaluationLabel')" :rowspan="line.reportRowspan" class="center-cell">{{ line.report.evaluationLabel }}</td>
                    </tr>
                  </template>
                </tbody>
              </table>
            </div>
            <div class="flex flex-col gap-3 border-t border-slate-200 bg-slate-50 px-4 py-3 md:flex-row md:items-center md:justify-between">
              <span class="text-sm font-semibold text-slate-500">{{ t('productionEntry.total') }}: {{ filteredReports.length }}</span>
              <div class="flex items-center gap-3">
                <span class="text-sm text-slate-500">{{ t('productionEntry.rowsPerPage') }}</span>
                <el-select v-model="pageSize" size="small" style="width: 96px">
                  <el-option v-for="size in pageSizeOptions" :key="size" :label="String(size)" :value="size" />
                </el-select>
                <el-pagination
                  v-model:current-page="currentPage"
                  :page-size="pageSize"
                  :total="filteredReports.length"
                  layout="prev, pager, next"
                  background
                />
              </div>
            </div>
          </div>
        </el-form>
      </section>

      <aside class="lg:col-span-3">
        <div class="rounded-lg border border-slate-200 bg-white p-3 shadow-sm">
          <h3 class="text-xs font-black uppercase tracking-wider text-slate-500 border-b pb-1.5 mb-2">{{ t('productionEntry.results') }}</h3>
          
          <div v-if="showResult" class="space-y-1.5">
            <div v-for="item in oeeCards" :key="item.key" class="rounded border px-2.5 py-1.5 flex items-center justify-between" :class="item.cardClass">
              <span class="text-[11px] font-bold text-slate-600 uppercase">{{ item.label }}</span>
              <span class="text-base font-black" :class="item.textClass">{{ item.value }}</span>
            </div>
            
            <div class="mt-2 rounded py-1.5 text-center text-xs font-black uppercase tracking-wide" :class="resultBadgeClass">
              {{ resultLabel }}
            </div>
          </div>

          <div v-else class="py-12 border-2 border-dashed border-slate-200 rounded-lg text-center text-xs font-semibold text-slate-400">
            {{ t('productionEntry.noResult') }}
          </div>

          <div class="mt-4 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
            <h4 class="font-bold mb-2 text-slate-900">{{ t('productionEntry.instructions.title') }}</h4>
            <ul class="list-disc list-inside space-y-1">
              <li>{{ t('productionEntry.instructions.edit') }}</li>
              <li>{{ t('productionEntry.instructions.delete') }}</li>
              <li>{{ t('productionEntry.instructions.search') }}</li>
            </ul>
          </div>
        </div>
      </aside>

    </div>
  </div>
</template>

<script setup>
import { computed, inject, nextTick, onMounted, ref, watch } from 'vue'
import { Operation } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { Check, Minus, Plus, RotateCcw, Save, Trash2 } from 'lucide-vue-next'
import { masterApi, productionApi } from '@/services/api'
import { getSession } from '@/services/auth'
import { formatPercent, getOeeColor } from '@/composables/useOee'
import { useI18n } from '@/i18n'
import ReportConfirmationStatus from '@/components/ReportConfirmationStatus.vue'

const { t } = useI18n()

const products = ref([])
const lines = ref([])
const machines = ref([])
const leaders = ref([])
const processOptions = ref([])
const processNameById = ref({})
const shifts = ref([])
const saving = ref(false)
const showResult = ref(false)
const result = ref(null)
const currentUser = inject('currentUser', computed(() => ({ name: 'NgÆ°á»i Ä‘Äƒng nháº­p', fullName: 'NgÆ°á»i dÃ¹ng' })))
const myReports = ref([])
const myReportsLoading = ref(false)
const operatorFilter = ref('')
const selectedReports = ref([])
const editedReportId = ref(null)
const confirmingReportId = ref(null)
const currentPage = ref(1)
const pageSize = ref(5)
const pageSizeOptions = [5, 20, 50, 100]
const session = computed(() => getSession())
const formRef = ref(null)
const leaderSelectRef = ref(null)
const productSelectRef = ref(null)
const processSelectRef = ref(null)
const downtimeCategorySelectRefs = ref({})
const downtimeReasonSelectRefs = ref({})
const numberKeypad = ref({
  visible: false,
  type: '',
  field: '',
  index: null,
  labelKey: 'productionEntry.inputQuantity',
  buffer: '',
  max: 999999,
})
const textKeypad = ref({
  visible: false,
  target: '',
  index: null,
  mode: 'text',
  buffer: '',
  queryActive: false,
})

const reportOperators = computed(() => [...new Set(myReports.value
  .map(report => String(report.operatorName || report.createdBy || '').trim())
  .filter(Boolean))].sort((a, b) => a.localeCompare(b)))

const filteredReports = computed(() => operatorFilter.value
  ? myReports.value.filter(report => String(report.operatorName || report.createdBy || '').trim() === operatorFilter.value)
  : myReports.value)

const paginatedReports = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  const end = start + pageSize.value
  return filteredReports.value.slice(start, end)
})

const myReportRows = computed(() => paginatedReports.value.flatMap(buildReportTableRows))

const textKeypadPlaceholder = computed(() => {
  const labels = {
    leader: t('productionEntry.enterResponsibleLeader') || t('productionEntry.responsibleLeader'),
    product: t('productionEntry.scanBarcode'),
    process: t('productionEntry.selectProcesses'),
    downtimeCategory: t('productionEntry.downtimeCategory'),
    downtimeReason: t('productionEntry.downtimeReason'),
  }
  return labels[textKeypad.value.target] || ''
})

const textKeypadDisplayValue = computed(() => (
  textKeypad.value.buffer || textKeypadPlaceholder.value || t('common.search')
))

function openGlobalVirtualKeyboard(detail) {
  window.dispatchEvent(new CustomEvent('global-virtual-keyboard:open', { detail }))
}

function updateGlobalVirtualKeyboard(detail) {
  window.dispatchEvent(new CustomEvent('global-virtual-keyboard:update', { detail }))
}

function closeGlobalVirtualKeyboard() {
  window.dispatchEvent(new CustomEvent('global-virtual-keyboard:close'))
}

const filteredLeaderOptions = computed(() => filterTextKeypadOptions('leader', leaders.value, leader => `${leader.label} ${leader.value} ${leader.username}`))
const filteredProductOptions = computed(() => filterTextKeypadOptions('product', products.value, product => `${product.partNumber} ${product.partName} ${product.customer || ''}`))
const filteredProcessOptions = computed(() => filterTextKeypadOptions('process', processOptions.value, process => `${formatProcessOption(process)} ${process.process || ''} ${process.processName || ''}`))

function localTodayString() {
  const now = new Date()
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

const form = ref({
  reportDate: localTodayString(),
  lineCode: '',
  machineCode: '',
  shiftName: '',
  partNumber: '',
  partName: '',
  lotNo: '',
  cycleTime: '',
  processId: null,
  downtimeMinutes: 0,
  inputQuantity: 0,
  goodQuantity: 0,
  defectQuantity: 0,
  internalDefectQuantity: 0,
  externalDefectQuantity: 0,
  company: '',
  responsibleLeader: '',
  employmentStatus: 'NORMAL',
  downtimeReason: '',
  downtimeReasons: [''],
  downtimeItems: [{ reasonCategoryCode: '', reason: '', minutes: 0 }],
  lotRows: [],
})

const requiredTrigger = ['blur', 'change']
const formRules = computed(() => ({
  reportDate: [{ required: true, message: requiredMessage(t('productionEntry.reportDate')), trigger: requiredTrigger }],
  lineCode: [{ required: true, message: requiredMessage(t('productionEntry.line')), trigger: requiredTrigger }],
  machineCode: [{ required: true, message: requiredMessage(t('productionEntry.machine')), trigger: requiredTrigger }],
  shiftName: [{ required: true, message: requiredMessage(t('productionEntry.shift')), trigger: requiredTrigger }],
  responsibleLeader: [{ required: true, message: requiredMessage(t('productionEntry.responsibleLeader')), trigger: requiredTrigger }],
  partNumber: [{ required: true, message: requiredMessage(t('productionEntry.partNumber')), trigger: requiredTrigger }],
  processId: [{ required: true, message: requiredMessage(t('productionEntry.processes')), trigger: requiredTrigger }],
  inputQuantity: [{ validator: validatePositiveInputQuantity, trigger: requiredTrigger }],
}))

function requiredMessage(label) {
  return t('productionEntry.messages.requiredField', { field: cleanLabel(label) })
}

function cleanLabel(label) {
  return String(label || '').replace(/\s+/g, ' ').trim()
}

function validatePositiveInputQuantity(_rule, value, callback) {
  if (Number(value || 0) > 0) {
    callback()
    return
  }
  callback(new Error(t('productionEntry.messages.inputQuantityRequired')))
}
// --- Quản lý Trạng thái Ẩn/Hiện Cột ---
const columnVisibility = ref({
  reportDate: true,
  lineCode: true,
  shiftName: true,
  machineCode: true,
  partNumber: true,
  partName: true,
  processIds: true,
  company: true,
  operatorName: true,
  employmentStatus: true,
  responsibleLeader: true,
  downtimeReason: true,
  downtimeTime: true,
  responsibility: true,
  deductionPercent: true,
  totalOperatingMinutes: true,
  downtimeMinutes: true,
  inputGoodDefect: true,
  internalDefectQuantity: true,
  externalDefectQuantity: true,
  lotNo: true,
  shiftStandardTimeMinutes: true,
  dailyTargetDayQuantity: true,
  dailyTargetQuantity: true,
  productionEfficiency: true,
  dailyTargetEfficiency: true,
  availabilityRate: true,
  performanceRate: true,
  qualityRate: true,
  oee: true,
  evaluationLabel: true,
})

const checkAll = ref(true)
const isIndeterminate = ref(false)

// Cấu hình danh sách cột theo key chuẩn của Bảng
const allColumns = computed(() => [
  { key: 'reportDate', label: t('productionEntry.table.reportDate') },
  { key: 'lineCode', label: t('productionEntry.table.lineCode') },
  { key: 'shiftName', label: t('productionEntry.table.shiftName'), class: 'reason-col2' },
  { key: 'machineCode', label: t('productionEntry.table.machineCode') },
  { key: 'partNumber', label: t('productionEntry.table.partNumber') },
  { key: 'partName', label: t('productionEntry.table.partName') },
  { key: 'processIds', label: t('productionEntry.table.processIds') },
  { key: 'company', label: t('productionEntry.table.company') },
  { key: 'operatorName', label: t('productionEntry.table.operatorName') },
  { key: 'employmentStatus', label: t('productionEntry.table.employmentStatus') },
  { key: 'responsibleLeader', label: t('productionEntry.table.responsibleLeader') },
  { key: 'downtimeReason', label: t('productionEntry.table.downtimeReason'), class: 'reason-col' },
  { key: 'downtimeTime', label: t('productionEntry.table.downtimeTime') },
  { key: 'responsibility', label: t('productionEntry.table.responsibility') },
  { key: 'deductionPercent', label: t('productionEntry.table.deductionPercent') },
  { key: 'totalOperatingMinutes', label: t('productionEntry.table.totalOperatingMinutes') },
  { key: 'downtimeMinutes', label: t('productionEntry.table.downtimeMinutes') },
  { key: 'inputGoodDefect', label: t('productionEntry.table.inputGoodDefect') },
  { key: 'internalDefectQuantity', label: t('productionEntry.table.internalDefectQuantity') },
  { key: 'externalDefectQuantity', label: t('productionEntry.table.externalDefectQuantity') },
  { key: 'lotNo', label: t('productionEntry.table.lotNo') },
  { key: 'shiftStandardTimeMinutes', label: t('productionEntry.table.shiftStandardTimeMinutes') },
  { key: 'dailyTargetDayQuantity', label: t('productionEntry.table.dailyTargetDayQuantity') },
  { key: 'dailyTargetQuantity', label: t('productionEntry.table.dailyTargetQuantity') },
  { key: 'productionEfficiency', label: t('productionEntry.table.productionEfficiency') },
  { key: 'dailyTargetEfficiency', label: t('productionEntry.table.dailyTargetEfficiency') },
  { key: 'availabilityRate', label: t('productionEntry.table.availabilityRate') },
  { key: 'performanceRate', label: t('productionEntry.table.performanceRate') },
  { key: 'qualityRate', label: t('productionEntry.table.qualityRate'), class: 'reason-col1' },
  { key: 'oee', label: t('productionEntry.table.oee') },
  { key: 'evaluationLabel', label: t('productionEntry.table.evaluationLabel'), class: 'reason-col2' },
])

const isColVisible = (key) => columnVisibility.value[key] !== false

// Include the selection and confirmation columns, which are always visible.
const currentVisibleColCount = computed(() => {
  const visibleCount = Object.values(columnVisibility.value).filter(Boolean).length
  return visibleCount + 2
})

const handleCheckAllChange = (val) => {
  Object.keys(columnVisibility.value).forEach(key => {
    columnVisibility.value[key] = val
  })
  isIndeterminate.value = false
  saveColumnVisibility()
}

const handleColumnChange = () => {
  const values = Object.values(columnVisibility.value)
  const checkedCount = values.filter(Boolean).length
  checkAll.value = checkedCount === values.length
  isIndeterminate.value = checkedCount > 0 && checkedCount < values.length
  saveColumnVisibility()
}

const saveColumnVisibility = () => {
  localStorage.setItem('reports_v9_cols', JSON.stringify(columnVisibility.value))
}

const loadColumnVisibility = () => {
  const saved = localStorage.getItem('reports_v9_cols')
  if (saved) {
    try {
      const parsed = JSON.parse(saved)
      Object.keys(parsed).forEach(key => {
        if (columnVisibility.value[key] !== undefined) {
          columnVisibility.value[key] = parsed[key]
        }
      })
      const values = Object.values(columnVisibility.value)
      const checkedCount = values.filter(Boolean).length
      checkAll.value = checkedCount === values.length
      isIndeterminate.value = checkedCount > 0 && checkedCount < values.length
    } catch (e) {
      console.error(e)
    }
  }
}
const defaultDowntimeReasons = [
]
const downtimeCategories = ref([])
const downtimeReasons = ref(defaultDowntimeReasons.map(value => ({ categoryCode: '', label: value, value })))

function normalizeLeader(user) {
  const fullName = String(user?.fullName || '').trim()
  const username = String(user?.username || '').trim()
  const displayName = fullName || username
  return {
    username,
    value: displayName,
    label: username && fullName ? `${fullName} (${username})` : displayName,
  }
}

function filteredDowntimeReasons(categoryCode) {
  if (!categoryCode) return downtimeReasons.value
  return downtimeReasons.value.filter(reason => reason.categoryCode === categoryCode)
}

function normalizeDowntimeReasons(value) {
  if (Array.isArray(value)) {
    const reasons = value.map(item => String(item || '').trim()).filter(Boolean)
    return reasons.length ? reasons : ['']
  }
  const reasons = String(value || '')
    .split(/\s*[;ï¼›]\s*/)
    .map(item => item.trim())
    .filter(Boolean)
  return reasons.length ? reasons : ['']
}

function splitLotNos(value) {
  return String(value || '')
    .split(/\s*[;ï¼›]\s*/)
    .map(item => item.trim())
    .filter(Boolean)
}

function sameLotNo(a, b) {
  return String(a || '').trim() === String(b || '').trim()
}

function distributeQuantity(total, count, index) {
  const safeTotal = Number(total || 0)
  if (count <= 1) return safeTotal
  const base = Math.floor(safeTotal / count)
  const remainder = safeTotal % count
  return base + (index < remainder ? 1 : 0)
}

function lotDisplayRows(row) {
  if (Array.isArray(row.lots) && row.lots.length) {
    return row.lots.map(lot => {
      const inputQuantity = Number(lot.inputQuantity || 0)
      const internalDefectQuantity = Number(lot.internalDefectQuantity || 0)
      const externalDefectQuantity = Number(lot.externalDefectQuantity || 0)
      const defectQuantity = lot.defectQuantity ?? (internalDefectQuantity + externalDefectQuantity)
      const goodQuantity = lot.goodQuantity ?? Math.max(inputQuantity - Number(defectQuantity || 0), 0)

      return {
        lotNo: lot.lotNo || '-',
        inputGoodDefect: `${inputQuantity} / ${goodQuantity} / ${defectQuantity}`,
        inputQuantity,
        goodQuantity,
        defectQuantity,
        internalDefectQuantity,
        externalDefectQuantity,
      }
    })
  }

  const lotNos = splitLotNos(row.lotNo)
  const count = Math.max(lotNos.length, 1)
  return Array.from({ length: count }, (_, index) => {
    const inputQuantity = distributeQuantity(row.inputQuantity, count, index)
    const internalDefectQuantity = distributeQuantity(row.internalDefectQuantity, count, index)
    const externalDefectQuantity = distributeQuantity(row.externalDefectQuantity, count, index)
    const defectQuantity = internalDefectQuantity + externalDefectQuantity
    const goodQuantity = Math.max(inputQuantity - defectQuantity, 0)

    return {
      lotNo: lotNos[index] || '-',
      inputGoodDefect: `${inputQuantity} / ${goodQuantity} / ${defectQuantity}`,
      inputQuantity,
      goodQuantity,
      defectQuantity,
      internalDefectQuantity,
      externalDefectQuantity,
    }
  })
}

function normalizeDowntimeItems(reasonValue, minutesValue = null) {
  const reasons = normalizeDowntimeReasons(reasonValue)
  const minutes = minutesValue === null || minutesValue === undefined || minutesValue === '' ? 0 : Number(minutesValue || 0)
  return reasons.map((value, index) => {
    const match = String(value).match(/^(.*?)(?:\s+-\s+(\d+))$/)
    if (match) {
      return {
        reasonCategoryCode: resolveDowntimeCategoryCode(match[1].trim()),
        reason: match[1].trim(),
        minutes: Number(match[2] || 0),
      }
    }
    return {
      reasonCategoryCode: resolveDowntimeCategoryCode(value),
      reason: value,
      minutes: index === 0 ? minutes : 0,
    }
  })
}

function createDowntimeItem() {
  return { reasonCategoryCode: '', reason: '', minutes: 0 }
}

function lotDowntimeKey(lotIndex, downtimeIndex) {
  return `lot:${lotIndex}:${downtimeIndex}`
}

function parseLotDowntimeKey(index) {
  if (typeof index !== 'string' || !index.startsWith('lot:')) return null
  const [, lotIndex, downtimeIndex] = index.split(':')
  return {
    lotIndex: Number(lotIndex),
    downtimeIndex: Number(downtimeIndex),
  }
}

function addDowntimeItem(index = form.value.downtimeItems.length - 1) {
  const key = parseLotDowntimeKey(index)
  if (key) {
    const lot = form.value.lotRows[key.lotIndex]
    if (!lot) return
    if (!Array.isArray(lot.downtimeItems)) lot.downtimeItems = [createDowntimeItem()]
    lot.downtimeItems.splice(key.downtimeIndex + 1, 0, createDowntimeItem())
    return
  }
  form.value.downtimeItems.splice(Number(index) + 1, 0, createDowntimeItem())
}

function getDowntimeItem(index = 0) {
  const key = parseLotDowntimeKey(index)
  if (key) {
    const lot = form.value.lotRows[key.lotIndex]
    if (!lot) return null
    if (!Array.isArray(lot.downtimeItems)) lot.downtimeItems = [createDowntimeItem()]
    if (!lot.downtimeItems[key.downtimeIndex]) lot.downtimeItems[key.downtimeIndex] = createDowntimeItem()
    return lot.downtimeItems[key.downtimeIndex]
  }
  if (index === 0) {
    if (!form.value.downtimeItems[0]) form.value.downtimeItems = [createDowntimeItem()]
    return form.value.downtimeItems[0]
  }
  return form.value.downtimeItems[index] || null
}

function pairedDowntimeItems() {
  return [
    ...form.value.downtimeItems,
    ...form.value.lotRows.flatMap(item => Array.isArray(item.downtimeItems) ? item.downtimeItems : []),
  ].filter(Boolean)
}

function downtimeRowsWithLotNos() {
  return [
    ...form.value.downtimeItems.map(item => ({ ...item, lotNo: form.value.lotNo })),
    ...form.value.lotRows.flatMap(lot => (
      Array.isArray(lot.downtimeItems)
        ? lot.downtimeItems.map(item => ({ ...item, lotNo: lot.lotNo }))
        : []
    )),
  ]
}

function decrementDowntimeMinutes(index) {
  const item = getDowntimeItem(index)
  if (!item) return
  item.minutes = Math.max(Number(item.minutes || 0) - 1, 0)
}

function incrementDowntimeMinutes(index) {
  const item = getDowntimeItem(index)
  if (!item) return
  item.minutes = Math.min(Number(item.minutes || 0) + 1, 1440)
}

function maxQuantityForField(field) {
  if (field === 'inputQuantity') return 999999
  return Number(form.value.inputQuantity || 999999)
}

function decrementQuantity(field) {
  form.value[field] = Math.max(Number(form.value[field] || 0) - 1, 0)
}

function incrementQuantity(field) {
  form.value[field] = Math.min(Number(form.value[field] || 0) + 1, maxQuantityForField(field))
}

function maxLotQuantityForField(item, field) {
  if (field === 'inputQuantity') return 999999
  return Number(item?.inputQuantity || 999999)
}

function decrementLotQuantity(item, field) {
  if (!item) return
  item[field] = Math.max(Number(item[field] || 0) - 1, 0)
}

function incrementLotQuantity(item, field) {
  if (!item) return
  item[field] = Math.min(Number(item[field] || 0) + 1, maxLotQuantityForField(item, field))
}

function createLotRow() {
  return { inputQuantity: 0, internalDefectQuantity: 0, externalDefectQuantity: 0, lotNo: '', downtimeItems: [createDowntimeItem()] }
}

function addLotRow(index = form.value.lotRows.length - 1) {
  form.value.lotRows.splice(index + 1, 0, createLotRow())
}

function removeLotRow(index) {
  form.value.lotRows.splice(index, 1)
}

function openQuantityKeypad(field) {
  textKeypad.value.visible = false
  numberKeypad.value = {
    visible: true,
    type: 'quantity',
    field,
    index: null,
    labelKey: quantityKeypadLabelKey(field),
    buffer: valueToKeypadBuffer(form.value[field]),
    max: maxQuantityForField(field),
  }
  openGlobalVirtualKeyboard({
    id: `production-number-${field}`,
    numeric: true,
    mode: 'number',
    value: numberKeypad.value.buffer,
    placeholder: t(numberKeypad.value.labelKey),
    max: numberKeypad.value.max,
    onInput: value => applyNumberKeypadValue(value),
    onClose: closeNumberKeypad,
  })
}

function openDowntimeKeypad(index) {
  const item = getDowntimeItem(index)
  textKeypad.value.visible = false
  numberKeypad.value = {
    visible: true,
    type: 'downtime',
    field: 'minutes',
    index,
    labelKey: 'productionEntry.downtimeMinutes',
    buffer: valueToKeypadBuffer(item?.minutes),
    max: 1440,
  }
  openGlobalVirtualKeyboard({
    id: `production-downtime-${index}`,
    numeric: true,
    mode: 'number',
    value: numberKeypad.value.buffer,
    placeholder: t(numberKeypad.value.labelKey),
    max: numberKeypad.value.max,
    onInput: value => applyNumberKeypadValue(value),
    onClose: closeNumberKeypad,
  })
}

function selectFocusedInput(event) {
  nextTick(() => {
    const input = event?.target
    if (input && typeof input.select === 'function') {
      input.select()
    }
  })
}

function handleQuantityFocus(field, event) {
  openQuantityKeypad(field)
  selectFocusedInput(event)
}

function handleDowntimeFocus(index, event) {
  openDowntimeKeypad(index)
  selectFocusedInput(event)
}

function quantityKeypadLabelKey(field) {
  const labels = {
    inputQuantity: 'productionEntry.inputQuantity',
    internalDefectQuantity: 'productionEntry.internalDefectQuantity',
    externalDefectQuantity: 'productionEntry.externalDefectQuantity',
  }
  return labels[field] || 'productionEntry.inputQuantity'
}

function valueToKeypadBuffer(value) {
  const number = Number(value || 0)
  return number > 0 ? String(number) : ''
}

function syncQuantityKeypad(field, value) {
  if (numberKeypad.value.visible && numberKeypad.value.type === 'quantity' && numberKeypad.value.field === field) {
    numberKeypad.value.buffer = valueToKeypadBuffer(value)
    updateGlobalVirtualKeyboard({ id: `production-number-${field}`, value: numberKeypad.value.buffer })
  }
}

function syncDowntimeKeypad(index, value) {
  if (numberKeypad.value.visible && numberKeypad.value.type === 'downtime' && numberKeypad.value.index === index) {
    numberKeypad.value.buffer = valueToKeypadBuffer(value)
    updateGlobalVirtualKeyboard({ id: `production-downtime-${index}`, value: numberKeypad.value.buffer })
  }
}

function applyNumberKeypadValue(buffer) {
  const text = String(buffer || '').replace(/\D/g, '')
  const normalized = text.replace(/^0+(?=\d)/, '')
  const value = normalized ? Math.min(Number(normalized), Number(numberKeypad.value.max || 999999)) : 0
  numberKeypad.value.buffer = value > 0 ? String(value) : ''
  if (numberKeypad.value.type === 'quantity') {
    form.value[numberKeypad.value.field] = value
    return
  }
  if (numberKeypad.value.type === 'downtime') {
    const item = getDowntimeItem(numberKeypad.value.index)
    if (item) item.minutes = value
  }
}

function pressNumberKey(key) {
  applyNumberKeypadValue(`${numberKeypad.value.buffer}${key}`)
}

function backspaceNumberKeypad() {
  applyNumberKeypadValue(numberKeypad.value.buffer.slice(0, -1))
}

function clearNumberKeypad() {
  applyNumberKeypadValue('')
}

function closeNumberKeypad() {
  numberKeypad.value.visible = false
}

function removeDowntimeItem(index) {
  const key = parseLotDowntimeKey(index)
  if (key) {
    const lot = form.value.lotRows[key.lotIndex]
    if (!lot) return
    if (!Array.isArray(lot.downtimeItems) || lot.downtimeItems.length === 1) {
      lot.downtimeItems = [createDowntimeItem()]
      return
    }
    lot.downtimeItems.splice(key.downtimeIndex, 1)
    return
  }
  if (form.value.downtimeItems.length === 1) {
    form.value.downtimeItems = [createDowntimeItem()]
    return
  }
  form.value.downtimeItems.splice(index, 1)
}

function formatDowntimeReasonsForSave() {
  return downtimeRowsWithLotNos()
    .map(item => {
      const reason = String(item.reason || '').trim()
      if (!reason) return ''
      return `${reason} - ${Number(item.minutes || 0)}`
    })
    .filter(Boolean)
    .join('ï¼› ')
}

function downtimeRowsForSave() {
  return downtimeRowsWithLotNos()
    .map(item => ({
      reasonCategoryCode: item.reasonCategoryCode || '',
      reason: String(item.reason || '').trim(),
      minutes: Number(item.minutes || 0),
      lotNo: String(item.lotNo || '').trim(),
    }))
    .filter(item => item.reason || item.minutes > 0 || item.reasonCategoryCode)
}

function downtimeDisplayRows(row) {
  if (Array.isArray(row.downtimes) && row.downtimes.length) {
    return row.downtimes
      .map(item => formatDowntimeDisplay(item.reason, item.minutes))
      .filter(item => item.reason || item.minutes)
  }
  const reasons = normalizeDowntimeReasons(row.downtimeReason)
  return reasons.length ? reasons.map(parseDowntimeDisplay) : [{ reason: '-', minutes: '-' }]
}

function downtimeRowsForTable(row) {
  if (Array.isArray(row.downtimes) && row.downtimes.length) {
    return row.downtimes
      .map(item => ({
        ...formatDowntimeDisplay(item.reason, item.minutes),
        lotNo: String(item.lotNo || '').trim(),
      }))
      .filter(item => item.reason || item.minutes)
  }
  return downtimeDisplayRows(row).map(item => ({ ...item, lotNo: '' }))
}

function formatDowntimeDisplay(reason, minutes) {
  const reasonText = String(reason || '').trim() || '-'
  const minuteValue = Number(minutes || 0)
  return {
    reason: reasonText,
    minutes: minuteValue > 0 ? formatNumber(minuteValue, 0) : '-',
  }
}

function parseDowntimeDisplay(value) {
  const text = String(value || '').trim()
  const match = text.match(/^(.*?)(?:\s+-\s+(\d+))?$/)
  return {
    reason: match?.[1]?.trim() || '-',
    minutes: match?.[2] ? formatNumber(match[2], 0) : '-',
  }
}

function buildReportTableRows(report) {
  const detailLines = detailLinesForReport(report)
  const rows = detailLines.map((line, index) => ({
    key: `${report.id || 'report'}-${index}`,
    report,
    reportRowspan: detailLines.length,
    showReport: index === 0,
    showLot: false,
    lotRowspan: 1,
    lot: line.lot,
    downtime: line.downtime,
  }))

  let index = 0
  while (index < rows.length) {
    const lot = rows[index].lot
    if (!lot) {
      index++
      continue
    }
    let groupEnd = index
    while (groupEnd + 1 < rows.length && sameLot(lot, rows[groupEnd + 1].lot)) {
      groupEnd++
    }
    rows[index].showLot = true
    rows[index].lotRowspan = groupEnd - index + 1
    index = groupEnd + 1
  }

  return rows
}

function detailLinesForReport(report) {
  const lots = lotDisplayRows(report)
  const downtimes = downtimeRowsForTable(report)
  const hasDowntimeLotNo = downtimes.some(item => item.lotNo)

  if (!hasDowntimeLotNo) {
    const lineCount = Math.max(lots.length, downtimes.length, 1)
    return Array.from({ length: lineCount }, (_, index) => ({
      lot: lots[index] || null,
      downtime: downtimes[index] || { reason: '-', minutes: '-', lotNo: '' },
    }))
  }

  const lines = []
  lots.forEach(lot => {
    const lotDowntimes = downtimes.filter(downtime => sameLotNo(downtime.lotNo, lot.lotNo))
    if (!lotDowntimes.length) {
      lines.push({ lot, downtime: { reason: '-', minutes: '-', lotNo: lot.lotNo } })
      return
    }
    lotDowntimes.forEach(downtime => lines.push({ lot, downtime }))
  })
  downtimes
    .filter(downtime => !lots.some(lot => sameLotNo(downtime.lotNo, lot.lotNo)))
    .forEach(downtime => lines.push({ lot: null, downtime }))

  return lines.length ? lines : [{ lot: null, downtime: { reason: '-', minutes: '-', lotNo: '' } }]
}

function sameLot(left, right) {
  if (!left || !right) return false
  return sameLotNo(left.lotNo, right.lotNo)
    && Number(left.inputQuantity || 0) === Number(right.inputQuantity || 0)
    && Number(left.goodQuantity || 0) === Number(right.goodQuantity || 0)
    && Number(left.defectQuantity || 0) === Number(right.defectQuantity || 0)
    && Number(left.internalDefectQuantity || 0) === Number(right.internalDefectQuantity || 0)
    && Number(left.externalDefectQuantity || 0) === Number(right.externalDefectQuantity || 0)
}

function formatLotNosForSave() {
  return [
    form.value.lotNo,
    ...form.value.lotRows.map(item => item.lotNo),
  ]
    .map(value => String(value || '').trim())
    .filter(Boolean)
    .join('ï¼› ')
}

function lotRowsForSave() {
  return [
    {
      lotNo: form.value.lotNo,
      inputQuantity: Number(form.value.inputQuantity || 0),
      goodQuantity: Number(baseGoodQuantity.value || 0),
      defectQuantity: Number(form.value.internalDefectQuantity || 0) + Number(form.value.externalDefectQuantity || 0),
      internalDefectQuantity: Number(form.value.internalDefectQuantity || 0),
      externalDefectQuantity: Number(form.value.externalDefectQuantity || 0),
    },
    ...form.value.lotRows.map(item => {
      const internalDefectQuantity = Number(item.internalDefectQuantity || 0)
      const externalDefectQuantity = Number(item.externalDefectQuantity || 0)
      return {
        lotNo: item.lotNo,
        inputQuantity: Number(item.inputQuantity || 0),
        goodQuantity: Number(lotRowGoodQuantity(item) || 0),
        defectQuantity: internalDefectQuantity + externalDefectQuantity,
        internalDefectQuantity,
        externalDefectQuantity,
      }
    }),
  ].filter(row => {
    const lotNo = String(row.lotNo || '').trim()
    return lotNo || row.inputQuantity > 0 || row.internalDefectQuantity > 0 || row.externalDefectQuantity > 0
  })
}

const totalDowntimeMinutes = computed(() => pairedDowntimeItems().reduce((sum, item) => sum + Number(item.minutes || 0), 0))

function resolveDowntimeCategoryCode(reasonValue) {
  const reason = downtimeReasons.value.find(item => item.value === reasonValue)
  return reason?.categoryCode || ''
}

const filteredMachines = computed(() => {
  if (!form.value.lineCode) return machines.value
  const selectedLine = form.value.lineCode.toLowerCase()
  return machines.value.filter(machine => (machine.lineCode || '').toLowerCase() === selectedLine)
})

const selectedShiftMinutes = computed(() => {
  const shift = shifts.value.find(s => s.shiftName === form.value.shiftName)
  return shift?.standardTimeMinutes ?? null
})

const actualOperatingMinutes = computed(() => {
  const shiftMinutes = Number(selectedShiftMinutes.value || 0)
  const downtime = Number(totalDowntimeMinutes.value || 0)
  if (shiftMinutes <= 0) return 0
  return Math.max(shiftMinutes - downtime, 0)
})

const lotRowsInputQuantity = computed(() => form.value.lotRows.reduce((sum, item) => sum + Number(item.inputQuantity || 0), 0))
const lotRowsInternalDefectQuantity = computed(() => form.value.lotRows.reduce((sum, item) => sum + Number(item.internalDefectQuantity || 0), 0))
const lotRowsExternalDefectQuantity = computed(() => form.value.lotRows.reduce((sum, item) => sum + Number(item.externalDefectQuantity || 0), 0))
const totalInputQuantity = computed(() => Number(form.value.inputQuantity || 0) + lotRowsInputQuantity.value)
const totalInternalDefectQuantity = computed(() => Number(form.value.internalDefectQuantity || 0) + lotRowsInternalDefectQuantity.value)
const totalExternalDefectQuantity = computed(() => Number(form.value.externalDefectQuantity || 0) + lotRowsExternalDefectQuantity.value)

function lotRowGoodQuantity(item) {
  const input = Number(item?.inputQuantity || 0)
  const defect = Number(item?.internalDefectQuantity || 0) + Number(item?.externalDefectQuantity || 0)
  return Math.max(input - defect, 0)
}

const baseGoodQuantity = computed(() => {
  const input = Number(form.value.inputQuantity || 0)
  const defect = Number(form.value.internalDefectQuantity || 0) + Number(form.value.externalDefectQuantity || 0)
  return Math.max(input - defect, 0)
})

const calculatedGoodQuantity = computed(() => Math.max(totalInputQuantity.value - totalDefectQuantity.value, 0))

const totalDefectQuantity = computed(() => totalInternalDefectQuantity.value + totalExternalDefectQuantity.value)

const responsibilityPreview = computed(() => {
  const input = Number(totalInputQuantity.value || 0)
  if (input <= 0) return 0
  return Number(totalInternalDefectQuantity.value || 0) / input
})

const deductionPercentPreview = computed(() => Math.max(Number(responsibilityPreview.value || 0) - 0.0027, 0))

const dailyTargetPreview = computed(() => {
  const actualMinutes = Number(actualOperatingMinutes.value || 0)
  const cycleTime = Number(form.value.cycleTime || 0)
  if (actualMinutes <= 0 || cycleTime <= 0) return null
  return Math.floor((actualMinutes * 60) / cycleTime)
})

const dailyTargetDayPreview = computed(() => {
  const shiftMinutes = Number(selectedShiftMinutes.value || 0)
  const cycleTime = Number(form.value.cycleTime || 0)
  if (shiftMinutes <= 0 || cycleTime <= 0) return null
  return Math.floor((shiftMinutes * 60) / cycleTime)
})

async function loadMyReports(params = {}) {
  myReportsLoading.value = true
  try {
    myReports.value = await productionApi.myReports(params)
    selectedReports.value = selectedReports.value
      .map(selected => myReports.value.find(report => report.id === selected.id))
      .filter(report => report && canModifyReport(report))
  } catch (error) {
    console.warn('Failed to load operator reports', error)
    myReports.value = []
  } finally {
    myReportsLoading.value = false
  }
}

function handleSelectionChange(selection) {
  selectedReports.value = selection || []
}

function isReportSelectedForTable(id) {
  return selectedReports.value.some(item => item.id === id)
}

function toggleMyReportSelection(report, checked) {
  if (!canModifyReport(report)) return
  if (!report?.id) return
  if (checked) {
    if (!isReportSelectedForTable(report.id)) selectedReports.value = [...selectedReports.value, report]
    return
  }
  selectedReports.value = selectedReports.value.filter(item => item.id !== report.id)
}

function handleRowClick(report) {
  if (!report) return
  if (!canModifyReport(report)) {
    ElMessage.warning(t('productionEntry.messages.selectedForReport'))
    return
  }
  selectedReports.value = [report]
  populateFormForEdit(report)
  editedReportId.value = report.id
  ElMessage.info(t('productionEntry.messages.selectedForEdit'))
}

function canModifyReport(report) {
  const role = session.value.role
  const username = session.value.username
  const fullName = session.value.fullName
  if (role === 'ROLE_ADMIN') return true
  if (!report || !username || report.confirmedAt) return false
  if (role === 'ROLE_LEADER' || role === 'ROLE_MANAGER') {
    return (samePerson(report.createdBy, username) || leaderMatchesReport(report, username, fullName)) && withinCreatedDays(report, 3)
  }
  return samePerson(report.createdBy, username) && withinCreatedDays(report, 1)
}

function canConfirmReport(report) {
  if (!report || report.confirmedAt || session.value.role !== 'ROLE_LEADER') return false
  const responsible = normalizePersonText(report.responsibleLeader)
  return Boolean(responsible && (responsible === normalizePersonText(session.value.username)
    || responsible === normalizePersonText(session.value.fullName)))
}

async function confirmReport(report) {
  if (!canConfirmReport(report) || confirmingReportId.value !== null) return
  if (!window.confirm(t('productionEntry.confirmation.prompt'))) return
  confirmingReportId.value = report.id
  try {
    await productionApi.confirmReport(report.id)
    if (editedReportId.value === report.id) resetForm()
    selectedReports.value = selectedReports.value.filter(item => item.id !== report.id)
    await loadMyReports()
    ElMessage.success(t('productionEntry.confirmation.success'))
  } catch (error) {
    ElMessage.error(`${t('productionEntry.confirmation.failed')}: ${error.message}`)
  } finally {
    confirmingReportId.value = null
  }
}

function leaderMatchesReport(report, username, fullName) {
  const responsibleLeader = normalizePersonText(report.responsibleLeader)
  const normalizedUsername = normalizePersonText(username)
  const normalizedFullName = normalizePersonText(fullName)
  return responsibleLeader
    && (responsibleLeader === normalizedUsername
      || responsibleLeader === normalizedFullName
      || (normalizedUsername && responsibleLeader.includes(normalizedUsername))
      || (normalizedFullName && responsibleLeader.includes(normalizedFullName)))
}

function withinCreatedDays(report, days) {
  const createdAt = report?.createdAt ? new Date(report.createdAt).getTime() : null
  if (createdAt && !Number.isNaN(createdAt)) {
    return createdAt >= Date.now() - days * 24 * 60 * 60 * 1000
  }
  const reportDate = report?.reportDate ? new Date(`${report.reportDate}T00:00:00`).getTime() : null
  if (!reportDate || Number.isNaN(reportDate)) return false
  const todayStart = new Date()
  todayStart.setHours(0, 0, 0, 0)
  return reportDate >= todayStart.getTime() - days * 24 * 60 * 60 * 1000
}

function samePerson(left, right) {
  return normalizePersonText(left) === normalizePersonText(right)
}

function normalizePersonText(value) {
  return String(value || '')
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/\s+/g, ' ')
}

function populateFormForEdit(report) {
  const lots = Array.isArray(report.lots) ? report.lots : []
  const firstLot = lots[0] || null
  const downtimes = Array.isArray(report.downtimes) ? report.downtimes : []
  form.value.reportDate = report.reportDate || localTodayString()
  form.value.lineCode = report.lineCode || ''
  form.value.machineCode = report.machineCode || ''
  form.value.shiftName = report.shiftName || ''
  form.value.partNumber = report.partNumber || ''
  form.value.partName = report.partName || ''
  form.value.lotNo = firstLot?.lotNo || report.lotNo || ''
  form.value.cycleTime = report.cycleTimeSeconds || ''
  form.value.processId = Array.isArray(report.processIds) ? (report.processIds[0] || null) : null
  form.value.downtimeMinutes = report.downtimeMinutes ?? 0
  form.value.inputQuantity = firstLot?.inputQuantity ?? report.inputQuantity ?? 0
  form.value.goodQuantity = firstLot?.goodQuantity ?? report.goodQuantity ?? 0
  form.value.defectQuantity = firstLot?.defectQuantity ?? report.defectQuantity ?? Math.max(Number(report.inputQuantity || 0) - Number(report.goodQuantity || 0), 0)
  form.value.internalDefectQuantity = firstLot?.internalDefectQuantity ?? report.internalDefectQuantity ?? form.value.defectQuantity
  form.value.externalDefectQuantity = firstLot?.externalDefectQuantity ?? report.externalDefectQuantity ?? 0
  form.value.company = report.company || ''
  form.value.responsibleLeader = report.responsibleLeader || ''
  form.value.employmentStatus = report.employmentStatus === 'TRAINEE' ? 'TRAINEE' : 'NORMAL'
  form.value.downtimeReason = report.downtimeReason || ''
  form.value.downtimeReasons = normalizeDowntimeReasons(report.downtimeReason)
  const normalizedDowntimes = downtimes.length
    ? downtimes.map(item => ({
        reasonCategoryCode: item.reasonCategoryCode || resolveDowntimeCategoryCode(item.reason),
        reason: item.reason || '',
        minutes: item.minutes ?? 0,
        lotNo: item.lotNo || '',
      }))
    : normalizeDowntimeItems(report.downtimeReason, report.downtimeMinutes)
  const firstDowntimes = normalizedDowntimes.filter(item => sameLotNo(item.lotNo, form.value.lotNo))
  form.value.downtimeItems = firstDowntimes.length ? firstDowntimes : [createDowntimeItem()]
  const unassignedDowntimes = normalizedDowntimes.filter(item => !String(item.lotNo || '').trim())
  const extraCount = Math.max(lots.length - 1, 0)
  form.value.lotRows = Array.from({ length: extraCount }, (_, index) => {
    const lot = lots[index + 1] || {}
    const lotDowntimes = normalizedDowntimes.filter(item => sameLotNo(item.lotNo, lot.lotNo))
    const fallbackDowntime = unassignedDowntimes[index + 1]
    return {
      inputQuantity: lot.inputQuantity ?? 0,
      internalDefectQuantity: lot.internalDefectQuantity ?? 0,
      externalDefectQuantity: lot.externalDefectQuantity ?? 0,
      lotNo: lot.lotNo || '',
      downtimeItems: lotDowntimes.length
        ? lotDowntimes
        : [fallbackDowntime || createDowntimeItem()],
    }
  })

  const product = products.value.find(p => p.partNumber === form.value.partNumber)
  if (product) {
    loadProductProcesses(product.id).then(updateCycleTimeFromSelectedProcess)
  }
}

async function editSelectedReport() {
  if (!selectedReports.value.length) {
    ElMessage.warning(t('productionEntry.messages.selectOneReportForEdit'))
    return
  }
  const report = selectedReports.value[0]
  if (!canModifyReport(report)) return
  populateFormForEdit(report)
  editedReportId.value = report.id
  ElMessage.info(t('productionEntry.messages.selectedForEdit'))
}

async function deleteSelectedReports() {
  if (!selectedReports.value.length) {
    ElMessage.warning(t('productionEntry.messages.selectOneReportToDelete'))
    return
  }
  const confirmed = window.confirm(t('productionEntry.messages.deleteConfirm'))
  if (!confirmed) return

  try {
    const ids = selectedReports.value.map(item => item.id)
    await productionApi.deleteReports(ids)
    ElMessage.success(t('productionEntry.messages.deleteSuccess'))
    selectedReports.value = []
    await loadMyReports()
  } catch (error) {
    ElMessage.error(t('productionEntry.messages.deleteFailed', { error: error.message }))
  }
}

function searchMyReports() {
  loadMyReports({
    reportDate: form.value.reportDate,
    lineCode: form.value.lineCode,
    shiftName: form.value.shiftName,
    partNumber: form.value.partNumber,
  })
}

function setDowntimeCategorySelectRef(el, index) {
  if (el) downtimeCategorySelectRefs.value[index] = el
}

function setDowntimeReasonSelectRef(el, index) {
  if (el) downtimeReasonSelectRefs.value[index] = el
}

function activeTextSelectRef() {
  return selectRefForTextTarget(textKeypad.value.target, textKeypad.value.index)
}

function selectRefForTextTarget(target, index = null) {
  if (target === 'leader') return leaderSelectRef.value
  if (target === 'product') return productSelectRef.value
  if (target === 'process') return processSelectRef.value
  if (target === 'downtimeCategory') return downtimeCategorySelectRefs.value[index]
  if (target === 'downtimeReason') return downtimeReasonSelectRefs.value[index]
  return null
}

async function reopenActiveTextSelect() {
  await nextTick()
  const select = activeTextSelectRef()
  if (!select) return
  syncActiveTextSelectQuery(select, textKeypad.value.buffer || '')
  select.focus?.()
  select.toggleMenu?.()
  select.expanded = true
  select.$el?.querySelector?.('input')?.focus?.()
}

function syncActiveTextSelectQuery(select = activeTextSelectRef(), query = textKeypad.value.buffer || '') {
  if (!select?.states) return
  select.states.inputValue = query
  select.handleQueryChange?.(query)
}

function resetTextSelectQuery(select = activeTextSelectRef()) {
  if (!select?.states) return
  select.states.inputValue = ''
  select.handleQueryChange?.('')
}

function noopSelectFilter() {
}

function openTextKeypad(target, index = null) {
  numberKeypad.value.visible = false
  const currentValue = currentTextKeypadValue(target, index)
  const isSameTarget = textKeypad.value.visible
    && textKeypad.value.target === target
    && textKeypad.value.index === index
  textKeypad.value = {
    visible: true,
    target,
    index,
    mode: initialTextKeypadMode(target, index),
    buffer: currentValue,
    queryActive: isSameTarget ? textKeypad.value.queryActive : false,
  }
  openGlobalVirtualKeyboard({
    id: `production-text-${target}-${index ?? 'main'}`,
    value: textKeypad.value.buffer,
    placeholder: textKeypadDisplayValue.value,
    mode: textKeypad.value.mode,
    onInput: value => setTextKeypadValue(value),
    onCommit: commitTextKeypadSelection,
    onClose: closeTextKeypad,
  })
  reopenActiveTextSelect()
}

function initialTextKeypadMode(target, index = null) {
  const value = currentTextKeypadValue(target, index)
  return value && /^[\d\s\-/.]+$/.test(value) ? 'number' : 'text'
}

function currentTextKeypadValue(target, index = null) {
  if (target === 'leader') return form.value.responsibleLeader || ''
  if (target === 'product') return form.value.partNumber || ''
  if (target === 'process') return selectedProcessText() || ''
  if (target === 'downtimeCategory') return selectedDowntimeCategoryText(index) || ''
  if (target === 'downtimeReason') return getDowntimeItem(index)?.reason || ''
  return ''
}

function selectKeypadPlaceholder(target, index, fallback) {
  const active = textKeypad.value.visible
    && textKeypad.value.target === target
    && (index === null || textKeypad.value.index === index)
  return active && textKeypad.value.buffer ? textKeypad.value.buffer : fallback
}

function closeTextKeypad() {
  textKeypad.value.visible = false
}

function commitTextKeypadSelection(value = textKeypad.value.buffer) {
  textKeypad.value.buffer = String(value || '')
  if (!normalizeTextKeypadSearch(textKeypad.value.buffer)) {
    resetTextSelectQuery()
    return
  }
  textKeypad.value.queryActive = true
  syncActiveTextSelectQuery()
  const target = textKeypad.value.target
  const index = textKeypad.value.index
  if (target === 'leader') {
    const option = firstMatchingTextKeypadOption(filteredLeaderOptions.value, leader => `${leader.label} ${leader.value} ${leader.username}`)
    if (option) form.value.responsibleLeader = option.value
  } else if (target === 'product') {
    const option = firstMatchingTextKeypadOption(filteredProductOptions.value, product => product.partNumber)
    if (option) {
      form.value.partNumber = option.partNumber
      onProductChange(option.partNumber)
    }
  } else if (target === 'process') {
    const option = firstMatchingTextKeypadOption(filteredProcessOptions.value, process => `${formatProcessOption(process)} ${process.process || ''} ${process.processName || ''}`)
    if (option) {
      form.value.processId = option.id
      onProcessSelectionChange(option.id)
    }
  } else if (target === 'downtimeCategory') {
    const option = firstMatchingTextKeypadOption(filteredDowntimeCategoryOptions(index), category => `${category.reasonCategoryCode} ${category.label}`)
    const item = getDowntimeItem(index)
    if (option && item) {
      item.reasonCategoryCode = option.reasonCategoryCode
      item.reason = ''
    }
  } else if (target === 'downtimeReason') {
    const option = firstMatchingTextKeypadOption(filteredDowntimeReasonOptions(index), reason => `${reason.label} ${reason.value}`)
    const item = getDowntimeItem(index)
    if (option && item) item.reason = option.value
  }
  activeTextSelectRef()?.blur?.()
}

function setTextKeypadValue(value) {
  textKeypad.value.buffer = String(value || '')
  textKeypad.value.queryActive = true
  reopenActiveTextSelect()
}

function pressTextKey(key) {
  setTextKeypadValue(`${textKeypad.value.buffer || ''}${key}`)
}

function backspaceTextKeypad() {
  setTextKeypadValue(String(textKeypad.value.buffer || '').slice(0, -1))
}

function clearTextKeypad() {
  setTextKeypadValue('')
}

function filterTextKeypadOptions(target, options, getSearchText, index = null) {
  const active = textKeypad.value.visible && textKeypad.value.target === target && (index === null || textKeypad.value.index === index)
  const term = active && textKeypad.value.queryActive ? normalizeTextKeypadSearch(textKeypad.value.buffer) : ''
  if (!term) return options
  return options.filter(option => normalizeTextKeypadSearch(getSearchText(option)).includes(term))
}

function filteredDowntimeCategoryOptions(index) {
  return filterTextKeypadOptions('downtimeCategory', downtimeCategories.value, category => `${category.reasonCategoryCode} ${category.label}`, index)
}

function filteredDowntimeReasonOptions(index) {
  const categoryCode = getDowntimeItem(index)?.reasonCategoryCode || ''
  return filterTextKeypadOptions('downtimeReason', filteredDowntimeReasons(categoryCode), reason => `${reason.label} ${reason.value}`, index)
}

function firstMatchingTextKeypadOption(options, getSearchText) {
  const term = normalizeTextKeypadSearch(textKeypad.value.buffer)
  if (!term) return options[0]
  return options.find(option => normalizeTextKeypadSearch(getSearchText(option)) === term) || options[0]
}

function selectedProcessText() {
  const selected = processOptions.value.find(process => process.id === form.value.processId)
  return selected ? formatProcessOption(selected) : ''
}

function selectedDowntimeCategoryText(index) {
  const code = getDowntimeItem(index)?.reasonCategoryCode
  if (!code) return ''
  return downtimeCategories.value.find(category => category.reasonCategoryCode === code)?.label || code
}

function normalizeTextKeypadSearch(value) {
  return String(value || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, '')
    .trim()
}

function onProductChange(partNumber) {
  const product = products.value.find(p => p.partNumber === partNumber)
  if (product) {
    form.value.partName = product.partName
    form.value.company = product.customer || ''
    form.value.cycleTime = ''
    form.value.processId = null
    loadProductProcesses(product.id)
  } else {
    form.value.partName = ''
    form.value.cycleTime = ''
    form.value.processId = null
    processOptions.value = []
  }
}

function onLeaderSelectChange() {
  closeTextKeypadAfterSelect('leader')
}

function onProductSelectChange(partNumber) {
  onProductChange(partNumber)
  closeTextKeypadAfterSelect('product')
}

function onProcessSelectChange(processId = null) {
  onProcessSelectionChange(processId)
  closeTextKeypadAfterSelect('process')
}

function onDowntimeCategorySelectChange(index) {
  const item = getDowntimeItem(index)
  if (item) item.reason = ''
  closeTextKeypadAfterSelect('downtimeCategory', index)
}

function onDowntimeReasonSelectChange(index) {
  closeTextKeypadAfterSelect('downtimeReason', index)
}

function closeTextKeypadAfterSelect(target, index = null) {
  const select = selectRefForTextTarget(target, index)
  const isActiveTarget = textKeypad.value.visible
    && textKeypad.value.target === target
    && (index === null || textKeypad.value.index === index)
  if (!isActiveTarget) return
  resetTextSelectQuery(select)
  textKeypad.value.buffer = currentTextKeypadValue(target, index)
  textKeypad.value.queryActive = false
  closeTextKeypad()
  closeGlobalVirtualKeyboard()
  nextTick(() => select?.blur?.())
}

function formatProcessOption(process) {
  return process?.processCode || ''
}

function onProcessSelectionChange(processId = null) {
  updateCycleTimeFromSelectedProcess(processId)
}

function updateCycleTimeFromSelectedProcess(processId = form.value.processId) {
  const selected = processOptions.value.find(process => process.id === processId)
  const cycleTime = Number(selected?.cycleTimeSeconds || 0)
  form.value.cycleTime = cycleTime > 0 ? Number(cycleTime.toFixed(2)) : ''
}

function onLineChange() {
  const options = filteredMachines.value
  const currentStillValid = options.some(machine => machine.machineCode === form.value.machineCode)
  if (!form.value.lineCode) {
    form.value.machineCode = ''
    return
  }
  if (!currentStillValid) {
    form.value.machineCode = options[0]?.machineCode || ''
  }
}

async function loadProductProcesses(productId) {
  try {
    const productProcesses = await masterApi.getProductProcesses(productId)
    mergeProcessNames(productProcesses)
    processOptions.value = productProcesses.filter(process => process.active !== false)
  } catch (error) {
    processOptions.value = []
    console.warn('KhÃ´ng táº£i Ä‘Æ°á»£c danh sÃ¡ch cÃ´ng Ä‘oáº¡n', error)
  }
}

function mergeProcessNames(processes = []) {
  processNameById.value = {
    ...processNameById.value,
    ...processes.reduce((map, process) => {
      if (process?.id) map[process.id] = process.processCode || process.process || ''
      return map
    }, {}),
  }
}

async function loadProcessNamesForProducts(productList = products.value) {
  const processGroups = await Promise.all(
    productList
      .filter(product => product.id)
      .map(product => masterApi.getProductProcesses(product.id).catch(() => []))
  )
  processGroups.forEach(mergeProcessNames)
}

function formatProcessIds(processIds) {
  if (!Array.isArray(processIds) || processIds.length === 0) return '-'
  return processIds.map(id => processNameById.value[id]).filter(Boolean).join(' + ') || '-'
}

function employmentStatusLabel(value) {
  return value === 'TRAINEE'
    ? t('productionEntry.employmentStatuses.trainee')
    : t('productionEntry.employmentStatuses.normal')
}

function resetForm() {
  form.value.reportDate = localTodayString()
  form.value.partNumber = ''
  form.value.partName = ''
  form.value.lotNo = ''
  form.value.cycleTime = ''
  form.value.processId = null
  processOptions.value = []
  form.value.downtimeMinutes = 0
  form.value.downtimeReason = ''
  form.value.downtimeReasons = ['']
  form.value.downtimeItems = [{ reasonCategoryCode: '', reason: '', minutes: 0 }]
  form.value.lotRows = []
  form.value.inputQuantity = 0
  form.value.goodQuantity = 0
  form.value.defectQuantity = 0
  form.value.internalDefectQuantity = 0
  form.value.externalDefectQuantity = 0
  form.value.responsibleLeader = ''
  form.value.employmentStatus = 'NORMAL'
  editedReportId.value = null
  selectedReports.value = []
  showResult.value = false
  result.value = null
}

function autoSelectShiftByTime() {
  if (!shifts.value.length || form.value.shiftName) return

  const now = new Date()
  const currentMinutes = now.getHours() * 60 + now.getMinutes()

  const matchingShift = shifts.value.find(shift => {
    const range = extractShiftRange(shift)
    if (!range) return false
    const [startMinutes, endMinutes] = range

    if (startMinutes <= endMinutes) {
      return currentMinutes >= startMinutes && currentMinutes < endMinutes
    }
    return currentMinutes >= startMinutes || currentMinutes < endMinutes
  })

  if (matchingShift) {
    form.value.shiftName = matchingShift.shiftName
  }
}

function extractShiftRange(shift) {
  const startMinutes = shift.startTime ? parseTimeString(shift.startTime) : null
  const endMinutes = shift.endTime ? parseTimeString(shift.endTime) : null
  if (startMinutes != null && endMinutes != null) {
    return [startMinutes, endMinutes]
  }

  const label = shift.shiftName || ''
  const match = label.match(/(\d{1,2}:\d{2})-(\d{1,2}:\d{2})/)
  if (!match) return null

  const parsedStart = parseTimeString(match[1])
  const parsedEnd = parseTimeString(match[2])
  if (parsedStart == null || parsedEnd == null) return null

  return [parsedStart, parsedEnd]
}

function parseTimeString(value) {
  if (!value) return null
  const match = String(value).match(/^(\d{1,2}):(\d{2})$/)
  if (!match) return null
  const hours = Number(match[1])
  const minutes = Number(match[2])
  if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) return null
  return hours * 60 + minutes
}

async function loadInitialData() {
  try {
    const [productsRes, linesRes, machinesRes, shiftsRes, leadersRes, downtimeCategoriesRes, downtimeReasonsRes] = await Promise.all([
      masterApi.getProducts(),
      masterApi.getLines(),
      masterApi.getMachines(),
      masterApi.getShifts(),
      masterApi.getLeaders(),
      masterApi.getDowntimeReasonCategories().catch(() => []),
      masterApi.getDowntimeReasons().catch(() => []),
    ])

    products.value = productsRes.map(item => ({
      id: item.id,
      partNumber: item.code,
      partName: item.name,
      customer: item.customer || '',
    }))
    await loadProcessNamesForProducts(products.value)
    lines.value = linesRes.map(item => ({ id: item.id, lineCode: item.code, description: item.name }))
    machines.value = machinesRes.map(item => ({
      id: item.id,
      machineCode: item.machineCode,
      description: item.description,
      lineCode: item.lineCode || '',
    }))
    shifts.value = shiftsRes.map(item => ({
      id: item.id,
      shiftName: item.name,
      standardTimeMinutes: item.standardTimeMinutes,
      startTime: item.startTime || null,
      endTime: item.endTime || null,
    }))
    leaders.value = (leadersRes || []).map(normalizeLeader).filter(item => item.value)
    downtimeCategories.value = (downtimeCategoriesRes || [])
      .filter(item => item.active !== false)
      .map(item => ({
        reasonCategoryCode: item.reasonCategoryCode || '',
        label: `${item.reasonCategoryCode}. ${item.reasonCategoryText}`.trim(),
      }))
      .filter(item => item.reasonCategoryCode)
    const activeDowntimeReasons = (downtimeReasonsRes || [])
      .filter(item => item.active !== false)
      .map(item => {
        const value = `${item.reasonCode}. ${item.reasonText}`.trim()
        return {
          categoryCode: item.reasonCategoryCode || '',
          label: value,
          value,
        }
      })
      .filter(item => item.value)
    downtimeReasons.value = activeDowntimeReasons.length ? activeDowntimeReasons : defaultDowntimeReasons.map(value => ({ categoryCode: '', label: value, value }))

    if (!form.value.lineCode && lines.value.length) form.value.lineCode = lines.value[0].lineCode
    if (!form.value.machineCode && machines.value.length) {
      const machine = machines.value.find(m => m.lineCode === form.value.lineCode) || machines.value[0]
      form.value.machineCode = machine?.machineCode || ''
    }
    if (form.value.partNumber) {
      const product = products.value.find(p => p.partNumber === form.value.partNumber)
      if (product) await loadProductProcesses(product.id)
    }
    if (!form.value.shiftName && shifts.value.length) {
      autoSelectShiftByTime()
      if (!form.value.shiftName) form.value.shiftName = shifts.value[0].shiftName
    }
    await loadMyReports()
  } catch (error) {
    ElMessage.error(`${t('productionEntry.messages.loadFailed')}: ${error.message}`)
  }
}

async function saveReport() {
  try {
    await formRef.value?.validate()
  } catch {
    ElMessage.warning(t('productionEntry.messages.requiredFields'))
    return
  }
  if (!form.value.partNumber) {
    ElMessage.warning(t('productionEntry.messages.selectProduct'))
    return
  }
  if (!getSession()?.token) {
    ElMessage.error(t('productionEntry.messages.loginRequired'))
    return
  }
  saving.value = true
  try {
    const cycleTimeSeconds = Number(form.value.cycleTime || 0)
    if (!form.value.processId || cycleTimeSeconds <= 0) {
      ElMessage.warning(t('productionEntry.selectProcesses'))
      return
    }
    const payload = {
      reportDate: form.value.reportDate,
      lineCode: form.value.lineCode,
      shiftName: form.value.shiftName,
      machineCode: form.value.machineCode,
      partNumber: form.value.partNumber,
      partName: form.value.partName,
      lotNo: formatLotNosForSave(),
      cycleTimeSeconds,
      processIds: [form.value.processId],
      totalOperatingMinutes: Number(actualOperatingMinutes.value),
      downtimeMinutes: Number(totalDowntimeMinutes.value),
      inputQuantity: Number(totalInputQuantity.value),
      goodQuantity: Number(calculatedGoodQuantity.value),
      defectQuantity: Number(totalDefectQuantity.value),
      internalDefectQuantity: Number(totalInternalDefectQuantity.value || 0),
      externalDefectQuantity: Number(totalExternalDefectQuantity.value || 0),
      lotRows: lotRowsForSave(),
      downtimeRows: downtimeRowsForSave(),
      company: form.value.company,
      responsibleLeader: form.value.responsibleLeader,
      employmentStatus: form.value.employmentStatus || 'NORMAL',
      downtimeReason: formatDowntimeReasonsForSave(),
    }

    const saved = editedReportId.value
      ? await productionApi.update(editedReportId.value, payload)
      : await productionApi.create(payload)

    result.value = saved
    showResult.value = true
    ElMessage.success(t('productionEntry.messages.saveSuccess'))
    editedReportId.value = null
    selectedReports.value = []
    await loadMyReports()
  } catch (error) {
    ElMessage.error(`${t('productionEntry.messages.saveFailed')}: ${error.message}`)
  } finally {
    saving.value = false
  }
}

const oeeCards = computed(() => {
  if (!result.value) return []
  const r = result.value
  const oeeColor = getOeeColor(Number(r.oee || 0))
  return [
    { key: 'oee', label: 'OEE', value: formatPercent(Number(r.oee || 0)), textClass: oeeColor.text, cardClass: 'border-slate-200 bg-slate-50' },
    { key: 'prod-eff', label: t('productionEntry.productionEfficiency'), value: formatPercent(Number(r.productionEfficiency || 0)), textClass: 'text-amber-600', cardClass: 'border-amber-100 bg-amber-50' },
    { key: 'daily-target-eff', label: t('productionEntry.dailyTargetEfficiency'), value: formatPercent(Number(r.dailyTargetEfficiency || 0)), textClass: 'text-cyan-600', cardClass: 'border-cyan-100 bg-cyan-50' },
    { key: 'a', label: t('reports.dashboard.sections.availability'), value: formatPercent(r.availabilityRate), textClass: 'text-sky-600', cardClass: 'border-sky-100 bg-sky-50' },
    { key: 'p', label: t('reports.dashboard.sections.performance'), value: formatPercent(Number(r.performanceRate || 0)), textClass: 'text-indigo-600', cardClass: 'border-indigo-100 bg-indigo-50' },
    { key: 'q', label: t('reports.dashboard.sections.quality'), value: formatPercent(Number(r.qualityRate || 0)), textClass: 'text-emerald-600', cardClass: 'border-emerald-100 bg-emerald-50' },
    { key: 'responsibility', label: t('productionEntry.responsibility'), value: formatPercent(Number(r.responsibility || 0)), textClass: 'text-rose-600', cardClass: 'border-rose-100 bg-rose-50' },
    { key: 'deduction', label: t('productionEntry.deductionPercent'), value: formatPercent(Number(r.deductionPercent || 0)), textClass: 'text-rose-600', cardClass: 'border-rose-100 bg-rose-50' },
    { key: 'operator', label: t('productionEntry.table.operatorName'), value: r.operatorName || currentUser.value?.fullName || currentUser.value?.name || '-', textClass: 'text-slate-700', cardClass: 'border-slate-200 bg-white' },
    // { key: 'employment-status', label: t('productionEntry.table.employmentStatus'), value: employmentStatusLabel(r.employmentStatus), textClass: 'text-slate-700', cardClass: 'border-slate-200 bg-white' },
    { key: 'leader', label: t('productionEntry.table.responsibleLeader'), value: r.responsibleLeader || '-', textClass: 'text-slate-700', cardClass: 'border-slate-200 bg-white' },
  ]
})

function formatNumber(value, fractionDigits = 0) {
  if (value === null || value === undefined || value === '') return '-'
  return Number(value).toLocaleString('vi-VN', {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  })
}

function formatFloorNumber(value) {
  if (value === null || value === undefined || value === '') return '-'
  return Math.floor(Number(value || 0)).toLocaleString('vi-VN')
}

const resultLabel = computed(() => (result.value ? result.value.evaluationLabel : ''))
const resultBadgeClass = computed(() => {
  const oee = Number(result.value?.oee || 0)
  if (oee >= 0.85) return 'bg-emerald-100 text-emerald-800'
  if (oee >= 0.65) return 'bg-amber-100 text-amber-800'
  return 'bg-rose-100 text-rose-800'
})

watch(() => form.value.lineCode, () => {
  onLineChange()
})

watch([myReports, pageSize, operatorFilter], () => {
  const maxPage = Math.max(1, Math.ceil(filteredReports.value.length / pageSize.value))
  if (currentPage.value > maxPage) currentPage.value = maxPage
})

watch([() => form.value.partNumber, products], ([partNumber]) => {
  if (!partNumber) return
  const product = products.value.find(p => p.partNumber === partNumber)
  if (!product) return
  form.value.partName = product.partName
  if (!form.value.company) form.value.company = product.customer || ''
}, { immediate: true })

onMounted(loadInitialData)
onMounted(() => {
  loadColumnVisibility()
})
</script>

<style scoped>
/* Reset Element Plus compact height */
:deep(.el-form-item__label) {
  font-size: 0.8rem !important;
  font-weight: 700 !important;
  margin-bottom: 0.2rem !important;
  line-height: 1.2 !important;
}

:deep(.el-input__wrapper),
:deep(.el-select__wrapper) {
  min-height: 2.125rem !important;
  height: 2.125rem !important;
  padding-left: 0.5rem !important;
  padding-right: 0.5rem !important;
}

/* tÃ´ xÃ¡m toÃ n bá»™ cÃ¡c Ã´ readonly (ká»ƒ cáº£ Ã´ input wrapper vÃ  khung bÃªn trong) */
:deep(.el-input.is-disabled .el-input__wrapper),
:deep(.el-input .el-input__inner[readonly]),
:deep(.el-input__wrapper:has(input[readonly])) {
  background-color: #e2e8f0 !important; /* MÃ u xÃ¡m slate-200 rÃµ rÃ ng */
  border-color: #cbd5e1 !important;
  cursor: not-allowed;
}

:deep(.el-input__inner) {
  font-size: 0.925rem !important;
  font-weight: 700 !important;
}

/* Äáº£m báº£o chá»¯ trong Ã´ readonly váº«n Ä‘áº­m vÃ  dá»… nhÃ¬n */
:deep(.el-input__inner[readonly]) {
  color: #334155 !important; /* MÃ u chá»¯ xÃ¡m Ä‘áº­m slate-700 */
}

:deep(.el-input-number) {
  width: 100% !important;
}

:deep(.downtime-minutes-input .el-input__wrapper) {
  box-shadow: none !important;
  border-radius: 0 !important;
}

:deep(.quantity-stepper-input .el-input__wrapper) {
  box-shadow: none !important;
  border-radius: 0 !important;
}

.my-reports-excel-wrap {
  min-height: 180px;
  overflow: auto;
}

.my-reports-excel-table {
  min-width: 100%;
  width: max-content;
  border-collapse: collapse;
  table-layout: fixed !important;
  font-size: 13px;
}

.my-reports-excel-table th {
  position: sticky;
  top: 0;
  z-index: 2;
  background: #1f4e79;
  color: #fff;
  font-weight: 800;
  line-height: 1.3;
  text-align: center;
  resize: horizontal;
  overflow: auto;
  min-width: 90px;
}

.my-reports-excel-table th,
.my-reports-excel-table td {
  border: 1px solid #b2c5ee;
  padding: 7px 6px;
  vertical-align: middle;
}

.my-reports-excel-table td {
  background: #fff;
  color: #1f2937;
  font-weight: 600;
}

.my-reports-excel-table tr.selected-row td {
  background: #e0f2fe;
}

.my-reports-excel-table tr.locked-row td {
  background: #f8fafc;
  color: #94a3b8;
  cursor: not-allowed;
}

.select-col {
  width: 42px;
}

.reason-col {
  width: 260px;
}
.reason-col1 {
  width: 130px;
}
.reason-col2 {
  width: 200px;
}

.center-cell {
  text-align: center;
}

.number-cell {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.text-cell {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty-cell {
  height: 80px;
  text-align: center;
  color: #94a3b8;
}

.production-lot-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

@media (min-width: 768px) {
  .production-lot-grid {
    grid-template-columns: repeat(4, 160px) minmax(0, 1fr) !important;
  }

  .production-quantity-field {
    width: 160px;
    min-width: 160px;
    max-width: 160px;
  }

  .production-lotno-field {
    min-width: 0;
    width: 100%;
  }
}

:deep(.action-icon-button) {
  width: 2.125rem !important;
  min-width: 2.125rem !important;
  height: 2.125rem !important;
  padding: 0 !important;
  margin-left: 0 !important;
  flex: 0 0 2.125rem !important;
}
.el-form-item.is-error .el-form-item__content {
  border-color: var(--el-color-danger, #f56c6c) !important;
}

</style>
